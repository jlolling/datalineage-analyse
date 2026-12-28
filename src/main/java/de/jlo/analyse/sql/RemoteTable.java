package de.jlo.analyse.sql;

/**
 * A table in another database, used by an Exasol IMPORT or EXPORT statement
 * (IMPORT ... FROM EXA|ORA|JDBC AT ..., EXPORT ... INTO EXA|ORA|JDBC AT ...).
 */
public class RemoteTable {

	private final String type;
	private final String connection;
	private final boolean connectionName;
	private final String user;
	private final String tableName;

	/**
	 * @param type EXA, ORA or JDBC
	 * @param connection the AT clause: a connection string (host, Oracle connect string, JDBC URL)
	 * or the name of a connection object
	 * @param connectionName true if connection is the name of a connection object (host and database unknown)
	 * @param user the user of the USER clause or null
	 * @param tableName the table name as written in the statement
	 */
	public RemoteTable(String type, String connection, boolean connectionName, String user, String tableName) {
		this.type = type;
		this.connection = connection;
		this.connectionName = connectionName;
		this.user = user;
		this.tableName = tableName;
	}

	public String getType() {
		return type;
	}

	public String getConnection() {
		return connection;
	}

	public boolean isConnectionName() {
		return connectionName;
	}

	public String getUser() {
		return user;
	}

	public String getTableName() {
		return tableName;
	}

	@Override
	public boolean equals(Object o) {
		if (o instanceof RemoteTable) {
			RemoteTable r = (RemoteTable) o;
			return toString().equalsIgnoreCase(r.toString());
		}
		return false;
	}

	@Override
	public int hashCode() {
		return toString().toLowerCase().hashCode();
	}

	@Override
	public String toString() {
		return type + " AT " + connection + (user != null ? " USER " + user : "") + ": " + tableName;
	}

}
