package de.jlo.analyse.sql;

import java.util.Locale;

/**
 * A table found by the {@link StrictSQLParser}, its name split into database, schema and table
 * like {@link de.jlo.analyse.DatabaseLocation#createTable(String)} does for the tables of a component:
 * <ul>
 * <li><code>database.schema.table</code>: all three parts</li>
 * <li><code>schema.table</code>: schema and table, the database is the default database
 * (for MySQL/MariaDB, where database and schema are the same, <code>database.table</code>: database and table, no schema)</li>
 * <li><code>table</code>: only the table, the database is the default database</li>
 * </ul>
 * A name with more than three parts (e.g. the linked server of MS SQL Server <code>server.database.schema.table</code>)
 * keeps the leading parts in the database: <code>server.database</code>.
 * The parts keep the case of the statement, equals and hashCode ignore the case.
 */
public class SQLTable {

	private final String databaseName;
	private final String schemaName;
	private final String tableName;

	public SQLTable(String databaseName, String schemaName, String tableName) {
		if (tableName == null || tableName.trim().isEmpty()) {
			throw new IllegalArgumentException("tableName cannot be null or empty");
		}
		this.databaseName = emptyToNull(databaseName);
		this.schemaName = emptyToNull(schemaName);
		this.tableName = tableName.trim();
	}

	/**
	 * Splits a table name as listed by the parser.
	 * @param name the table name, with schema and database if written in the statement
	 * @param schemaIsDatabase true for databases where database and schema are the same (MySQL, MariaDB)
	 * @param defaultDatabase the database for names without database, can be null
	 * @return the table
	 */
	public static SQLTable parse(String name, boolean schemaIsDatabase, String defaultDatabase) {
		if (name == null || name.trim().isEmpty()) {
			throw new IllegalArgumentException("name cannot be null or empty");
		}
		name = name.trim();
		int lastDot = name.lastIndexOf('.');
		if (lastDot <= 0 || lastDot == name.length() - 1) {
			return new SQLTable(defaultDatabase, null, name);
		}
		String table = name.substring(lastDot + 1);
		String prefix = name.substring(0, lastDot);
		if (schemaIsDatabase) {
			return new SQLTable(prefix, null, table);
		}
		int schemaDot = prefix.lastIndexOf('.');
		if (schemaDot <= 0 || schemaDot == prefix.length() - 1) {
			return new SQLTable(defaultDatabase, prefix, table);
		}
		return new SQLTable(prefix.substring(0, schemaDot), prefix.substring(schemaDot + 1), table);
	}

	private static String emptyToNull(String s) {
		if (s == null || s.trim().isEmpty()) {
			return null;
		}
		return s.trim();
	}

	/**
	 * @return the database: written in the statement or the default database, null if unknown
	 */
	public String getDatabaseName() {
		return databaseName;
	}

	/**
	 * @return the schema: written in the statement or the default schema of the parser, null if none
	 * (always null if database and schema are the same)
	 */
	public String getSchemaName() {
		return schemaName;
	}

	/**
	 * @return the table name without schema and database
	 */
	public String getTableName() {
		return tableName;
	}

	/**
	 * @return database.schema.table, the parts database and schema only if known
	 * (database.table if database and schema are the same)
	 */
	public String getAbsoluteName() {
		StringBuilder sb = new StringBuilder();
		if (databaseName != null) {
			sb.append(databaseName).append('.');
		}
		if (schemaName != null) {
			sb.append(schemaName).append('.');
		}
		sb.append(tableName);
		return sb.toString();
	}

	@Override
	public boolean equals(Object o) {
		if (o instanceof SQLTable) {
			SQLTable other = (SQLTable) o;
			return equalsIgnoreCase(databaseName, other.databaseName)
					&& equalsIgnoreCase(schemaName, other.schemaName)
					&& equalsIgnoreCase(tableName, other.tableName);
		}
		return false;
	}

	private static boolean equalsIgnoreCase(String s1, String s2) {
		return s1 == null ? s2 == null : s1.equalsIgnoreCase(s2);
	}

	private static String lower(String s) {
		return s == null ? null : s.toLowerCase(Locale.ROOT);
	}

	@Override
	public int hashCode() {
		int h = 17;
		h = 31 * h + (databaseName == null ? 0 : lower(databaseName).hashCode());
		h = 31 * h + (schemaName == null ? 0 : lower(schemaName).hashCode());
		return 31 * h + lower(tableName).hashCode();
	}

	/**
	 * @return the absolute name, see {@link #getAbsoluteName()}
	 */
	@Override
	public String toString() {
		return getAbsoluteName();
	}

}
