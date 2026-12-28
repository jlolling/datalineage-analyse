package de.jlo.analyse.talend;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.jlo.analyse.DatabaseLocation;

/**
 * Extracts host, database and default schema from JDBC URLs.
 */
public class JdbcUrlParser {

	private static final Pattern DESCRIPTION_HOST = Pattern.compile("\\(\\s*HOST\\s*=\\s*([^)\\s]+)\\s*\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern DESCRIPTION_DB = Pattern.compile("\\(\\s*(?:SERVICE_NAME|SID)\\s*=\\s*([^)\\s]+)\\s*\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern ORACLE_HOST_PORT_DB = Pattern.compile("^([^:/]+)(?::(\\d+|%))?(?:[:/](.*))?$");

	private JdbcUrlParser() {}

	/**
	 * Parses a JDBC URL of any supported database.
	 * Supported: oracle, mysql, mariadb, postgresql, sqlserver, jtds:sqlserver, db2, exa (Exasol),
	 * sap (HANA), snowflake, redshift and other URLs of the form jdbc:sub://host:port/database?params.
	 * @param url the JDBC URL
	 * @return the location, never null, the parts are null if not known
	 */
	public static DatabaseLocation parse(String url) {
		if (url == null || url.trim().isEmpty()) {
			return new DatabaseLocation(null, null, null);
		}
		String s = url.trim();
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.startsWith("jdbc:oracle:")) {
			return parseOracle(s);
		} else if (lower.startsWith("jdbc:mysql:") || lower.startsWith("jdbc:mariadb:")) {
			String[] hd = hostAndPath(s);
			return DatabaseLocation.withSchemaIsDatabase(hd[0], firstPathSegment(hd[1]));
		} else if (lower.startsWith("jdbc:postgresql:") || lower.startsWith("jdbc:redshift:")) {
			String[] hd = hostAndPath(s);
			String schema = getParameter(s, "currentSchema");
			if (schema == null) {
				schema = "public";
			}
			return new DatabaseLocation(hd[0], firstPathSegment(hd[1]), schema);
		} else if (lower.startsWith("jdbc:sqlserver:")) {
			// jdbc:sqlserver://host\instance:port;databaseName=db;...
			String[] hd = hostAndPath(s);
			String database = getParameter(s, "databaseName");
			if (database == null) {
				database = getParameter(s, "database");
			}
			return new DatabaseLocation(hd[0], database, "dbo");
		} else if (lower.startsWith("jdbc:jtds:sqlserver:")) {
			String[] hd = hostAndPath(s);
			return new DatabaseLocation(hd[0], firstPathSegment(hd[1]), "dbo");
		} else if (lower.startsWith("jdbc:exa:")) {
			// jdbc:exa:host1..3:8563;schema=X
			String rest = s.substring("jdbc:exa:".length());
			String host = cutAt(cutAt(rest, ';'), ':');
			return new DatabaseLocation(host, null, getParameter(s, "schema"));
		} else if (lower.startsWith("jdbc:sap:")) {
			// SAP HANA: jdbc:sap://host:port/?databaseName=X&currentschema=Y
			String[] hd = hostAndPath(s);
			return new DatabaseLocation(hd[0], getParameter(s, "databaseName"), getParameter(s, "currentschema"));
		} else if (lower.startsWith("jdbc:snowflake:")) {
			String[] hd = hostAndPath(s);
			return new DatabaseLocation(hd[0], getParameter(s, "db"), getParameter(s, "schema"));
		} else {
			String[] hd = hostAndPath(s);
			return new DatabaseLocation(hd[0], firstPathSegment(hd[1]), getParameter(s, "currentSchema"));
		}
	}

	/**
	 * @return [host without port, path after the host (without leading /) or null]
	 */
	private static String[] hostAndPath(String url) {
		int pos = url.indexOf("//");
		if (pos < 0) {
			return new String[] {null, null};
		}
		String rest = url.substring(pos + 2);
		int end = rest.length();
		for (char c : new char[] {'/', ';', '?'}) {
			int p = rest.indexOf(c);
			if (p >= 0 && p < end) {
				end = p;
			}
		}
		String hostPort = rest.substring(0, end);
		String path = null;
		if (end < rest.length() && rest.charAt(end) == '/') {
			path = rest.substring(end + 1);
		}
		int at = hostPort.lastIndexOf('@'); // user:password@host
		if (at >= 0) {
			hostPort = hostPort.substring(at + 1);
		}
		String host = hostPort;
		if (host.startsWith("[")) {
			// IPv6
			int close = host.indexOf(']');
			if (close > 0) {
				host = host.substring(1, close);
			}
		} else {
			host = cutAt(host, ':');
			host = cutAt(host, '\\'); // MSSQL instance name
		}
		return new String[] {host, path};
	}

	private static String firstPathSegment(String path) {
		if (path == null) {
			return null;
		}
		String s = cutAt(cutAt(cutAt(path, '?'), ';'), '/');
		return s.isEmpty() ? null : s;
	}

	private static String cutAt(String s, char c) {
		int pos = s.indexOf(c);
		return pos >= 0 ? s.substring(0, pos) : s;
	}

	/**
	 * Reads a parameter (name case ignored) given as ?name=value, &amp;name=value or ;name=value.
	 */
	static String getParameter(String url, String name) {
		Pattern p = Pattern.compile("[?&;]" + Pattern.quote(name) + "=([^&;]*)", Pattern.CASE_INSENSITIVE);
		Matcher m = p.matcher(url);
		if (m.find()) {
			String value = m.group(1).trim();
			return value.isEmpty() ? null : value;
		}
		return null;
	}

	/**
	 * Extracts host and database from an Oracle JDBC URL. Supported forms:
	 * jdbc:oracle:thin:@host:port:SID, jdbc:oracle:thin:@//host:port/service,
	 * jdbc:oracle:thin:user/password@host:port/service,
	 * jdbc:oracle:thin:@(DESCRIPTION=...(HOST=h)...(SERVICE_NAME=s)) and
	 * jdbc:oracle:thin:@tns_alias (only the database is known).
	 * @param url the JDBC URL
	 * @return location without schema, host and database can be null
	 */
	public static DatabaseLocation parseOracle(String url) {
		if (url == null || url.trim().isEmpty()) {
			return DatabaseLocation.oracle(null, null, null);
		}
		String s = url.trim();
		int pos = s.lastIndexOf('@');
		if (pos >= 0) {
			s = s.substring(pos + 1).trim();
		} else if (s.toLowerCase(Locale.ROOT).startsWith("jdbc:")) {
			return DatabaseLocation.oracle(null, null, null);
		}
		if (s.startsWith("(")) {
			String host = find(DESCRIPTION_HOST, s);
			String database = find(DESCRIPTION_DB, s);
			return DatabaseLocation.oracle(host, database, null);
		}
		if (s.startsWith("//")) {
			s = s.substring(2);
		}
		s = cutAt(s, '?');
		Matcher m = ORACLE_HOST_PORT_DB.matcher(s);
		if (m.find()) {
			String host = m.group(1);
			String port = m.group(2);
			String database = m.group(3);
			if (port == null && database == null) {
				// only a TNS alias
				return DatabaseLocation.oracle(null, host, null);
			}
			return DatabaseLocation.oracle(host, database, null);
		}
		return DatabaseLocation.oracle(null, null, null);
	}

	private static String find(Pattern p, String s) {
		Matcher m = p.matcher(s);
		if (m.find()) {
			return m.group(1);
		}
		return null;
	}

}
