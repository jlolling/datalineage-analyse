package de.jlo.analyse;

import java.util.Locale;
import java.util.Objects;

public class DatabaseTable {

	private String tableName = null;
	private String databaseHost = null;
	private String databaseName = null;
	private boolean oracle = false;

	public DatabaseTable(String host, String table) {
		this(host, null, table);
	}

	/**
	 * All names are stored in lower case.
	 * @param host the database server, can be null
	 * @param database the database name (e.g. the Oracle SID or service name), can be null
	 * @param table the table name, with schema if known
	 */
	public DatabaseTable(String host, String database, String table) {
		if (table == null || table.trim().isEmpty()) {
			throw new IllegalArgumentException("table cannot be null or empty");
		}
		if (table.startsWith("null.")) {
			throw new IllegalArgumentException("table name contains null schema! table: " + table);
		}
		this.databaseHost = lower(emptyToNull(host));
		this.databaseName = lower(emptyToNull(database));
		this.tableName = lower(table);
	}

	public DatabaseTable(String combinedName) {
		int posHost = combinedName.lastIndexOf(":");
		if (posHost > 0) {
			this.databaseHost = lower(getHost(combinedName));
			this.tableName = lower(combinedName.substring(posHost + 1));
		} else {
			this.tableName = lower(combinedName);
		}
		if (tableName.startsWith("null.")) {
			throw new IllegalArgumentException("table name contains String null as schema! table: " + tableName);
		}
	}

	private static String emptyToNull(String s) {
		if (s == null || s.trim().isEmpty()) {
			return null;
		}
		return s.trim();
	}

	public static String getHost(String combinedName) {
		if (combinedName != null) {
			int posSlash = combinedName.indexOf("//");
			if (posSlash > 0) {
				combinedName = combinedName.substring(posSlash + 2);
			}
			int posHost = combinedName.lastIndexOf(":");
			if (posHost > 0) {
				return combinedName.substring(0, posHost);
			}
		}
		return null;
	}

	public static String getSchema(String combinedName) {
		if (combinedName != null) {
			int posHost = combinedName.lastIndexOf(":");
			if (posHost > 0) {
				return combinedName.substring(posHost + 1);
			}
		}
		return null;
	}

	/**
	 * @return host/database:table, the parts host and database only if known
	 */
	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		if (databaseHost != null) {
			sb.append(databaseHost);
		}
		if (databaseName != null) {
			sb.append("/");
			sb.append(databaseName);
		}
		if (sb.length() > 0) {
			sb.append(":");
		}
		sb.append(tableName);
		return sb.toString();
	}

	/**
	 * Host, database and table name are compared ignoring the case
	 * (names are stored in lower case, this also covers subclasses or future setters).
	 */
	@Override
	public boolean equals(Object o) {
		if (o instanceof DatabaseTable) {
			DatabaseTable other = (DatabaseTable) o;
			return equalsIgnoreCase(databaseHost, other.databaseHost)
					&& equalsIgnoreCase(databaseName, other.databaseName)
					&& equalsIgnoreCase(tableName, other.tableName);
		} else {
			return false;
		}
	}
	
	private static boolean equalsIgnoreCase(String s1, String s2) {
		return s1 == null ? s2 == null : s1.equalsIgnoreCase(s2);
	}
	
	private static String lower(String s) {
		return s == null ? null : s.toLowerCase(Locale.ROOT);
	}
	
	@Override
	public int hashCode() {
		return Objects.hash(lower(databaseHost), lower(databaseName), lower(tableName));
	}

	public String getTableName() {
		return tableName;
	}

	public String getDatabaseHost() {
		return databaseHost;
	}

	/**
	 * @return the database name (e.g. the Oracle SID or service name) or null if not known
	 */
	public String getDatabaseName() {
		return databaseName;
	}

	/**
	 * @return true for a table of an Oracle database: the database name is the instance (SID, service name, TNS alias)
	 */
	public boolean isOracle() {
		return oracle;
	}

	/**
	 * @param oracle true for a table of an Oracle database (not part of equals and hashCode)
	 */
	public void setOracle(boolean oracle) {
		this.oracle = oracle;
	}

}
