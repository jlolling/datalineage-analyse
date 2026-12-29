package de.jlo.analyse.talend;

import de.jlo.analyse.DatabaseLocation;

/**
 * Reads host, database and default schema of a database component with its own connection
 * (a connection component or e.g. a tMysqlInput not using an existing connection).
 * The database type is configured as DB_TYPE in table-components.properties.
 * Talend keeps the values of hidden parameters, therefore e.g. the Oracle connection type
 * decides which parameters are read.
 */
public class DatabaseLocationResolver {

	public static final String ORACLE = "ORACLE";
	public static final String MYSQL = "MYSQL";
	public static final String POSTGRESQL = "POSTGRESQL";
	public static final String MSSQL = "MSSQL";
	public static final String DB2 = "DB2";
	public static final String EXASOL = "EXASOL";
	public static final String JDBC = "JDBC";
	public static final String REDSHIFT = "REDSHIFT";
	/** host (account), database and schema are read from the parameters configured as HOST, DBNAME and SCHEMA */
	public static final String SNOWFLAKE = "SNOWFLAKE";
	/** SAP: host and system id (as database) are read from the parameters configured as HOST and DBNAME (per server type), no schema */
	public static final String SAP = "SAP";

	private final ContextVarResolver contextVarResolver;

	public DatabaseLocationResolver(ContextVarResolver contextVarResolver) {
		this.contextVarResolver = contextVarResolver;
	}

	/**
	 * @param c the component
	 * @param dbType one of the type constants
	 * @param jdbcUrlAttribute for JDBC: the parameter containing the JDBC URL
	 * @return the location
	 */
	public DatabaseLocation resolve(Component c, String dbType, String jdbcUrlAttribute) throws Exception {
		switch (dbType) {
		case ORACLE:
			return resolveOracle(c);
		case MYSQL:
			return DatabaseLocation.withSchemaIsDatabase(getHost(c, "HOST"), getValue(c, "DBNAME"));
		case POSTGRESQL:
		case REDSHIFT:
			return new DatabaseLocation(getHost(c, "HOST"), getValue(c, "DBNAME"), getValue(c, "SCHEMA_DB", "public"));
		case MSSQL:
			// the bulk components name the schema DB_SCHEMA
			return new DatabaseLocation(getHost(c, "HOST"), getValue(c, "DBNAME"), getValue(c, "SCHEMA_DB", getValue(c, "DB_SCHEMA", "dbo")));
		case DB2: {
			String schema = getValue(c, "TABLESCHEMA"); // tDB2Connection, tDB2Input...
			if (schema == null) {
				schema = getValue(c, "SCHEMA_DB"); // tCreateTable
			}
			if (schema == null) {
				schema = getValue(c, "USER");
			}
			return new DatabaseLocation(getHost(c, "HOST"), getValue(c, "DBNAME"), schema);
		}
		case EXASOL:
			// Exasol has no database names
			// DB_SCHEMA: tExasolConnection, tExasolInput..., SCHEMA_DB: tCreateTable
			return new DatabaseLocation(getHost(c, "HOST"), null, getValue(c, "DB_SCHEMA", getValue(c, "SCHEMA_DB")));
		case JDBC:
			return resolveJdbc(c, jdbcUrlAttribute);
		default:
			throw new Exception("Unknown DB_TYPE: " + dbType + " for component: " + c);
		}
	}

	private DatabaseLocation resolveOracle(Component c) throws Exception {
		String connectionType = c.getComponentValueByName("CONNECTION_TYPE");
		if (connectionType == null) {
			connectionType = "ORACLE_SID";
		}
		String host = null;
		String database = null;
		switch (connectionType) {
		case "ORACLE_OCI":
			database = getValue(c, "LOCAL_SERVICE_NAME");
			break;
		case "ORACLE_RAC": {
			DatabaseLocation loc = JdbcUrlParser.parseOracle(getValue(c, "RAC_URL"));
			host = loc.getHost();
			database = loc.getDatabase();
			break;
		}
		case "ORACLE_WALLET": {
			DatabaseLocation loc = JdbcUrlParser.parseOracle(getValue(c, "JDBC_URL"));
			host = loc.getHost();
			database = loc.getDatabase();
			break;
		}
		default: // ORACLE_SID and ORACLE_SERVICE_NAME
			host = getHost(c, "HOST");
			database = getValue(c, "DBNAME");
		}
		String schema = getValue(c, "SCHEMA_DB");
		if (schema == null && "ORACLE_WALLET".equals(connectionType) == false) {
			// without schema Oracle uses the schema of the user
			schema = getValue(c, "USER");
		}
		return DatabaseLocation.oracle(host, database, schema);
	}

	private DatabaseLocation resolveJdbc(Component c, String jdbcUrlAttribute) throws Exception {
		if ("false".equals(c.getComponentValueByName("configuration.setRawUrl"))) {
			// Talend component kit JDBCConnection with host and database instead of an URL
			String host = getHost(c, "configuration.host");
			String database = getValue(c, "configuration.database");
			String type = c.getComponentValueByName("configuration.dbType");
			if (type == null) {
				type = "";
			}
			switch (type) {
			case "MySQL":
			case "MariaDB":
			case "Aurora":
			case "SingleStore":
				return DatabaseLocation.withSchemaIsDatabase(host, database);
			case "PostgreSQL":
			case "Redshift":
				return new DatabaseLocation(host, database, "public");
			case "MSSQL":
			case "MSSQL_JTDS":
			case "SQLDWH":
				return new DatabaseLocation(host, database, "dbo");
			default:
				return new DatabaseLocation(host, database, null);
			}
		}
		if (jdbcUrlAttribute == null) {
			throw new Exception("Component " + c + " has DB_TYPE=JDBC but no JDBC_URL configured");
		}
		return JdbcUrlParser.parse(getValue(c, jdbcUrlAttribute));
	}

	/**
	 * Location of the source of a tExasolBulkExec importing from a remote database
	 * (IMPORT FROM EXA / ORA / JDBC). Only the parameters of the selected source are read.
	 * With an existing connection only its name in Exasol is known: no host and database.
	 * @return the location or null if the source is not a remote database (e.g. a file)
	 */
	public DatabaseLocation resolveExasolRemoteImport(Component c) throws Exception {
		String source = getValue(c, "SOURCE");
		if (source == null) {
			return null;
		}
		boolean useExisting = "true".equals(getValue(c, "REMOTE_USE_EXISTING_CONNECTION"));
		String user = "false".equals(getValue(c, "USE_REMOTE_ATHENTICATION")) ? null : getValue(c, "REMOTE_USER");
		String name = getValue(c, "REMOTE_EXISTING_CONNECTION_NAME");
		switch (source) {
		case "REMOTE_EXA":
			return useExisting ? remoteLocation("EXA", name, true, user) : remoteLocation("EXA", getValue(c, "REMOTE_EXA_HOST"), false, user);
		case "REMOTE_ORA":
			return useExisting ? remoteLocation("ORA", name, true, user) : remoteLocation("ORA", getValue(c, "REMOTE_ORA_URL"), false, user);
		case "REMOTE_JDBC":
			return useExisting ? remoteLocation("JDBC", name, true, user) : remoteLocation("JDBC", getValue(c, "REMOTE_JDBC_URL"), false, user);
		default:
			return null;
		}
	}

	/**
	 * Location of a database Exasol imports from or exports to (tExasolBulkExec, IMPORT and EXPORT statements).
	 * @param type EXA, ORA or JDBC
	 * @param connection Exasol host(s) with port, Oracle connect string or JDBC URL, or the name of a connection object
	 * @param connectionName true if connection is the name of a connection object: host and database are unknown
	 * @param user the remote user, for Oracle the default schema
	 * @return the location, the parts are null if not known
	 */
	public static DatabaseLocation remoteLocation(String type, String connection, boolean connectionName, String user) {
		String oracleSchema = "ORA".equalsIgnoreCase(type) ? user : null;
		if (connection == null || connectionName) {
			return "ORA".equalsIgnoreCase(type) ? DatabaseLocation.oracle(null, null, oracleSchema) : new DatabaseLocation(null, null, null);
		}
		switch (type.toUpperCase()) {
		case "EXA": {
			String host = connection.trim();
			int pos = host.indexOf(':');
			if (pos > 0) {
				host = host.substring(0, pos);
			}
			return new DatabaseLocation(host, null, null);
		}
		case "ORA": {
			DatabaseLocation loc = JdbcUrlParser.parseOracle(connection);
			return DatabaseLocation.oracle(loc.getHost(), loc.getDatabase(), oracleSchema);
		}
		case "JDBC":
			return JdbcUrlParser.parse(connection);
		default:
			return new DatabaseLocation(null, null, null);
		}
	}

	private String getHost(Component c, String attributeName) throws Exception {
		String host = getValue(c, attributeName);
		if (host != null && host.startsWith("[") == false) {
			// the port can be part of the host
			int pos = host.indexOf(':');
			if (pos > 0) {
				host = host.substring(0, pos);
			}
		}
		return host;
	}

	private String getValue(Component c, String attributeName, String defaultValue) throws Exception {
		String value = getValue(c, attributeName);
		return value != null ? value : defaultValue;
	}

	private String getValue(Component c, String attributeName) throws Exception {
		String value = c.getComponentValueByName(attributeName);
		if (value == null) {
			return null;
		}
		value = contextVarResolver.replace(value).replace("\"", "").replace(ContextVarResolver.PLACEHOLDER, "%").trim();
		return value.isEmpty() ? null : value;
	}

}
