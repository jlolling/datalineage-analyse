package de.jlo.analyse;

import de.jlo.analyse.sql.SQLTable;
import de.jlo.analyse.sql.StrictSQLParser;

/**
 * Where tables of a component live: the database server (host), the database name
 * (for Oracle the SID, service name or TNS alias) and the default schema used
 * for table names without schema.
 */
public class DatabaseLocation {

	private final String host;
	private final String database;
	private final String schema;
	private final boolean structured;
	private final boolean schemaIsDatabase;

	/**
	 * Location with database name as own field.
	 */
	public DatabaseLocation(String host, String database, String schema) {
		this(host, database, schema, true, false);
	}

	private DatabaseLocation(String host, String database, String schema, boolean structured, boolean schemaIsDatabase) {
		this.host = emptyToNull(host);
		this.database = emptyToNull(database);
		this.schema = emptyToNull(schema);
		this.structured = structured;
		this.schemaIsDatabase = schemaIsDatabase;
	}

	/**
	 * Location of a database where database and schema are the same (MySQL, MariaDB):
	 * in table names database.table the first part is the database.
	 */
	public static DatabaseLocation withSchemaIsDatabase(String host, String database) {
		return new DatabaseLocation(host, database, null, true, true);
	}

	/**
	 * Location for components without known database type: the database name
	 * is part of the default schema and so becomes the prefix of the table names.
	 */
	public static DatabaseLocation legacy(String host, String databaseAndSchema) {
		return new DatabaseLocation(host, null, databaseAndSchema, false, false);
	}

	private static String emptyToNull(String s) {
		if (s == null || s.trim().isEmpty()) {
			return null;
		}
		return s.trim();
	}

	public String getHost() {
		return host;
	}

	public String getDatabase() {
		return database;
	}

	public String getSchema() {
		return schema;
	}

	/**
	 * @return true if the database name is a field of its own (database type known)
	 */
	public boolean isStructured() {
		return structured;
	}

	/**
	 * @return true if database and schema are the same (MySQL, MariaDB)
	 */
	public boolean isSchemaIsDatabase() {
		return schemaIsDatabase;
	}

	/**
	 * Builds the table for a table found by the {@link StrictSQLParser}, the name already split into
	 * database, schema and table. A table without database gets the database of this location.
	 * For a location without known database type (legacy) the database stays part of the name.
	 * @param table the table of the parser
	 * @return the table
	 */
	public DatabaseTable createTable(SQLTable table) {
		if (structured == false) {
			// legacy: the database is part of the name
			return new DatabaseTable(host, database, table.toString());
		}
		String name = table.getSchemaName() != null ? table.getSchemaName() + "." + table.getTableName() : table.getTableName();
		return new DatabaseTable(host, table.getDatabaseName() != null ? table.getDatabaseName() : database, name);
	}

	/**
	 * Builds the table for a table name found in a component or SQL statement.
	 * For a known database type a name database.schema.table (or database.table for MySQL)
	 * sets the database, otherwise the database of this location is used.
	 * @param tableName table name, with schema if known
	 * @return the table
	 */
	public DatabaseTable createTable(String tableName) {
		if (structured) {
			int firstDot = tableName.indexOf('.');
			if (schemaIsDatabase) {
				if (firstDot > 0) {
					return new DatabaseTable(host, tableName.substring(0, firstDot), tableName.substring(firstDot + 1));
				}
			} else if (firstDot > 0 && tableName.indexOf('.', firstDot + 1) > firstDot + 1) {
				// database.schema.table
				return new DatabaseTable(host, tableName.substring(0, firstDot), tableName.substring(firstDot + 1));
			}
		}
		return new DatabaseTable(host, database, tableName);
	}

	@Override
	public String toString() {
		return "host=" + host + ", database=" + database + ", schema=" + schema;
	}

}
