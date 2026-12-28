package de.jlo.analyse.sql;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses the Exasol statements IMPORT and EXPORT, which JSqlParser does not know:
 * <pre>
 * IMPORT INTO local_table [(cols)] FROM {EXA | ORA | JDBC [DRIVER='d']} AT connection [USER 'u' IDENTIFIED BY 'p']
 *     {TABLE remote_table [(cols)] | STATEMENT 'select ...'}
 * IMPORT INTO local_table FROM [LOCAL] {CSV | FBV} ...
 * EXPORT {local_table [(cols)] | (select ...)} INTO {EXA | ORA | JDBC [DRIVER='d']} AT connection [USER ...]
 *     {TABLE remote_table [(cols)] [CREATED BY 'create table ...'] | STATEMENT 'insert ...'}
 * EXPORT local_table INTO [LOCAL] {CSV | FBV} ...
 * </pre>
 * The connection is a string (host, Oracle connect string, JDBC URL) or the name of a connection object.
 * Local tables are those of the Exasol database executing the statement, remote tables those of the other database.
 */
public class ExasolImportExportParser {

	private static final String STRING = "STRING";
	private static final String WORD = "WORD";
	private static final String PAREN = "PAREN";
	private static final String OTHER = "OTHER";

	private final List<String[]> tokens = new ArrayList<>(); // type, text
	private int pos = 0;

	private final List<String> localRead = new ArrayList<>();
	private final List<String> localWritten = new ArrayList<>();
	private final List<String> localQueries = new ArrayList<>();
	private String remoteType = null;
	private String connection = null;
	private boolean connectionName = false;
	private String user = null;
	private final List<String> remoteRead = new ArrayList<>();
	private final List<String> remoteWritten = new ArrayList<>();
	private final List<String> remoteStatements = new ArrayList<>();

	/**
	 * @return true if the statement is an Exasol IMPORT or EXPORT (comments before it are ignored)
	 */
	public static boolean isImportOrExport(String sql) {
		if (sql == null) {
			return false;
		}
		ExasolImportExportParser p = new ExasolImportExportParser();
		p.tokenize(sql);
		return p.isWord(0, "IMPORT") || p.isWord(0, "EXPORT");
	}

	/**
	 * Parses an IMPORT or EXPORT statement.
	 * @param sql the statement
	 */
	public void parse(String sql) {
		tokenize(sql);
		pos = 0;
		if (isWord(pos, "IMPORT")) {
			pos++;
			parseImport();
		} else if (isWord(pos, "EXPORT")) {
			pos++;
			parseExport();
		} else {
			throw new IllegalArgumentException("Not an IMPORT or EXPORT statement: " + sql);
		}
	}

	private void parseImport() {
		if (isWord(pos, "INTO")) {
			pos++;
			String target = name(pos);
			if (target != null) {
				localWritten.add(target);
				pos++;
			}
			skipParen();
		}
		if (isWord(pos, "FROM") == false) {
			return;
		}
		pos++;
		if (parseRemoteSource()) {
			while (pos < tokens.size()) {
				if (isWord(pos, "TABLE") && name(pos + 1) != null) {
					remoteRead.add(name(pos + 1));
					pos += 2;
					skipParen();
				} else if (isWord(pos, "STATEMENT") && isType(pos + 1, STRING)) {
					remoteStatements.add(text(pos + 1));
					pos += 2;
				} else {
					pos++;
				}
			}
		}
	}

	private void parseExport() {
		if (isType(pos, PAREN)) {
			localQueries.add(text(pos));
			pos++;
		} else if (name(pos) != null) {
			localRead.add(name(pos));
			pos++;
			skipParen();
		}
		if (isWord(pos, "INTO") == false) {
			return;
		}
		pos++;
		if (parseRemoteSource()) {
			while (pos < tokens.size()) {
				if (isWord(pos, "TABLE") && name(pos + 1) != null) {
					remoteWritten.add(name(pos + 1));
					pos += 2;
					skipParen();
				} else if ((isWord(pos, "STATEMENT") && isType(pos + 1, STRING))) {
					remoteStatements.add(text(pos + 1));
					pos += 2;
				} else if (isWord(pos, "CREATED") && isWord(pos + 1, "BY") && isType(pos + 2, STRING)) {
					remoteStatements.add(text(pos + 2));
					pos += 3;
				} else {
					pos++;
				}
			}
		}
	}

	/**
	 * Reads {EXA | ORA | JDBC [DRIVER = 'x']} AT connection [USER 'u' IDENTIFIED BY 'p'].
	 * @return true if the source or destination is a database, false for files (CSV, FBV, LOCAL) and scripts
	 */
	private boolean parseRemoteSource() {
		String type = isType(pos, WORD) ? text(pos).toUpperCase(Locale.ROOT) : null;
		if ("EXA".equals(type) == false && "ORA".equals(type) == false && "JDBC".equals(type) == false) {
			return false;
		}
		remoteType = type;
		pos++;
		if (isWord(pos, "DRIVER")) {
			pos++;
			if (isType(pos, OTHER) && "=".equals(text(pos))) {
				pos++;
			}
			pos++;
		}
		if (isWord(pos, "AT")) {
			pos++;
			if (isType(pos, STRING)) {
				connection = text(pos);
				connectionName = false;
			} else if (name(pos) != null) {
				connection = name(pos);
				connectionName = true;
			}
			pos++;
		}
		if (isWord(pos, "USER") && isType(pos + 1, STRING)) {
			user = text(pos + 1);
			pos += 2;
			if (isWord(pos, "IDENTIFIED") && isWord(pos + 1, "BY")) {
				pos += 3;
			}
		}
		return true;
	}

	private void skipParen() {
		if (isType(pos, PAREN)) {
			pos++;
		}
	}

	private boolean isType(int i, String type) {
		return i < tokens.size() && tokens.get(i)[0].equals(type);
	}

	private String text(int i) {
		return tokens.get(i)[1];
	}

	private boolean isWord(int i, String word) {
		return isType(i, WORD) && text(i).equalsIgnoreCase(word);
	}

	/**
	 * @return the identifier at the position (a word, possibly qualified and quoted) or null
	 */
	private String name(int i) {
		if (isType(i, WORD)) {
			String n = text(i);
			if (n.equalsIgnoreCase("FROM") || n.equalsIgnoreCase("INTO") || n.equalsIgnoreCase("AT")) {
				return null;
			}
			return n;
		}
		return null;
	}

	private void tokenize(String sql) {
		tokens.clear();
		int i = 0;
		int n = sql.length();
		while (i < n) {
			char c = sql.charAt(i);
			if (Character.isWhitespace(c)) {
				i++;
			} else if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') {
				while (i < n && sql.charAt(i) != '\n') {
					i++;
				}
			} else if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
				int end = sql.indexOf("*/", i + 2);
				i = end < 0 ? n : end + 2;
			} else if (c == '\'') {
				StringBuilder sb = new StringBuilder();
				i++;
				while (i < n) {
					char x = sql.charAt(i);
					if (x == '\'') {
						if (i + 1 < n && sql.charAt(i + 1) == '\'') {
							sb.append('\'');
							i += 2;
							continue;
						}
						i++;
						break;
					}
					sb.append(x);
					i++;
				}
				tokens.add(new String[] {STRING, sb.toString()});
			} else if (c == '(') {
				int depth = 0;
				int start = i;
				boolean inString = false;
				while (i < n) {
					char x = sql.charAt(i);
					if (x == '\'') {
						inString = !inString;
					} else if (inString == false) {
						if (x == '(') {
							depth++;
						} else if (x == ')') {
							depth--;
							if (depth == 0) {
								i++;
								break;
							}
						}
					}
					i++;
				}
				String inner = sql.substring(start + 1, Math.max(start + 1, i - 1));
				tokens.add(new String[] {PAREN, inner});
			} else if (isIdentifierChar(c) || c == '"') {
				int start = i;
				while (i < n) {
					char x = sql.charAt(i);
					if (x == '"') {
						int end = sql.indexOf('"', i + 1);
						i = end < 0 ? n : end + 1;
					} else if (isIdentifierChar(x) || x == '.') {
						i++;
					} else {
						break;
					}
				}
				tokens.add(new String[] {WORD, sql.substring(start, i)});
			} else {
				tokens.add(new String[] {OTHER, String.valueOf(c)});
				i++;
			}
		}
	}

	private static boolean isIdentifierChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_' || c == '$' || c == '#';
	}

	/** @return local tables read (EXPORT table) */
	public List<String> getLocalRead() {
		return localRead;
	}

	/** @return local tables written (IMPORT INTO table) */
	public List<String> getLocalWritten() {
		return localWritten;
	}

	/** @return local queries (EXPORT (select ...)), their tables are read */
	public List<String> getLocalQueries() {
		return localQueries;
	}

	/** @return EXA, ORA, JDBC or null if the other side is a file */
	public String getRemoteType() {
		return remoteType;
	}

	/** @return the connection string or the name of the connection object */
	public String getConnection() {
		return connection;
	}

	/** @return true if the connection is the name of a connection object */
	public boolean isConnectionName() {
		return connectionName;
	}

	/** @return the remote user or null */
	public String getUser() {
		return user;
	}

	/** @return remote tables read (IMPORT ... TABLE) */
	public List<String> getRemoteRead() {
		return remoteRead;
	}

	/** @return remote tables written (EXPORT ... TABLE) */
	public List<String> getRemoteWritten() {
		return remoteWritten;
	}

	/** @return remote statements (STATEMENT '...', CREATED BY '...'), executed in the remote database */
	public List<String> getRemoteStatements() {
		return remoteStatements;
	}

}
