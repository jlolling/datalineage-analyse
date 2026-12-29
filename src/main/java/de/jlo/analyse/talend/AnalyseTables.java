package de.jlo.analyse.talend;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import de.jlo.analyse.DatabaseLocation;
import de.jlo.analyse.DatabaseTable;
import de.jlo.analyse.sql.SQLCodeUtil;
import de.jlo.analyse.sql.RemoteTable;
import de.jlo.analyse.sql.SQLTable;
import de.jlo.analyse.sql.StrictSQLParser;

public class AnalyseTables {
	
	private Job job = null;
	private List<DatabaseTable> listInputTables = new ArrayList<>();
	private List<DatabaseTable> listOutputTables = new ArrayList<>();
	private List<DatabaseTable> listCreateTables = new ArrayList<>();
	private List<DatabaseTable> listDropTables = new ArrayList<>();
	private static Properties properties = new Properties();
	private static boolean loadPropertiesDone = false;
	private static final String propertiesFileName = "table-components.properties";
	private ContextVarResolver contextVarResolver = null;
	private DatabaseLocationResolver databaseLocationResolver = null;
	private String tableSeparator = ",";
	
	public AnalyseTables(Job job) throws Exception {
		this(job, null);
	}

	/**
	 * @param job the job to analyse
	 * @param context the context values to replace the context variables with, null: the context of the job (Job.getContext())
	 */
	public AnalyseTables(Job job, List<ContextParameter> context) throws Exception {
		if (job == null) {
			throw new IllegalArgumentException("job cannot be null");
		}
		this.job = job;
		loadProperties();
		contextVarResolver = new ContextVarResolver();
		contextVarResolver.setContext(context != null ? context : job.getContext());
		contextVarResolver.setJobName(job.getJobName());
		databaseLocationResolver = new DatabaseLocationResolver(contextVarResolver);
	}
	
	/**
	 * Reads a setting of table-components.properties for the component.
	 * If the component has a VARIANT_PARAM (e.g. tCreateTable.VARIANT_PARAM=DBTYPE),
	 * the setting name[value of that parameter].key is used first, then name.key.
	 */
	private String getProperty(Component c, String key) throws Exception {
		String name = c.getComponentName();
		String variantParam = properties.getProperty(name + ".VARIANT_PARAM");
		if (variantParam != null) {
			String variant = c.getComponentValueByName(variantParam);
			if (variant != null) {
				String value = properties.getProperty(name + "[" + variant + "]." + key);
				if (value != null) {
					return value;
				}
			}
		}
		return properties.getProperty(name + "." + key);
	}

	private static synchronized void loadProperties() throws Exception {
		if (loadPropertiesDone) {
			return;
		}
		try (InputStream is = AnalyseTables.class.getResourceAsStream("/" + propertiesFileName)) {
			properties.load(is);
			loadPropertiesDone = true;
		} catch (Exception e) {
			throw new Exception("Load properties from " + propertiesFileName + " failed: " + e.getMessage(), e);
		}
	}
	
	public void analyseTables() throws Exception {
		List<Component> listComponents = job.getComponents();
		String attrName = null;
		for (Component c : listComponents) {
			attrName = getActiveProperty(c, "QUERY");
			if (attrName != null) {
				String queryValue = c.getComponentValueByName(attrName);
				if (isNotEmpty(queryValue)) {
					analyseQuery(getDatabaseLocation(c, false), queryValue);
				}
			}
			// source of an import from a remote database (tExasolBulkExec)
			if ("EXASOL".equals(getProperty(c, "REMOTE_IMPORT"))) {
				analyseExasolRemoteImport(c);
			}
			// table read by an input component
			List<DatabaseTable> tables = getConfiguredTables(c, "SOURCE_TABLE", false);
			if (tables != null) {
				addInputTables(tables);
			}
			// table written by an output component
			tables = getConfiguredTables(c, "TARGET_TABLE", true);
			if (tables != null) {
				addOutputTables(tables);
			}
			// table created by a component (e.g. tCreateTable or an output component with table action create)
			tables = getConfiguredTables(c, "CREATE_TABLE", true);
			if (tables != null) {
				addCreateTables(tables);
			}
			// table dropped by a component (table action drop and create)
			tables = getConfiguredTables(c, "DROP_TABLE", true);
			if (tables != null) {
				addTables(listDropTables, tables);
			}
		}
	}
	
	private static boolean isNotEmpty(String value) {
		return value != null && value.replace("\"", "").trim().isEmpty() == false;
	}
	
	private void analyseQuery(DatabaseLocation location, String queryValue) throws Exception {
		String query = contextVarResolver.replace(queryValue);
		query = SQLCodeUtil.replaceGlobalMapVars(query);
		query = SQLCodeUtil.convertJavaToSqlCode(query);
		StrictSQLParser parser = new StrictSQLParser();
		parser.setDefaultSchema(location.getSchema());
		if (location.isStructured()) {
			parser.setDefaultDatabase(location.getDatabase());
			parser.setSchemaIsDatabase(location.isSchemaIsDatabase());
		}
		parser.parseScriptFromCode(query);
		// the parser splits the names into database, schema and table
		for (SQLTable t : parser.getTablesRead()) {
			addInputTable(location.createTable(t));
		}
		for (SQLTable t : parser.getTablesWritten()) {
			addOutputTable(location.createTable(t));
		}
		for (SQLTable t : parser.getTablesCreated()) {
			addCreateTable(location.createTable(t));
		}
		for (SQLTable t : parser.getTablesDropped()) {
			addTables(listDropTables, List.of(location.createTable(t)));
		}
		// tables of the other database of an Exasol IMPORT or EXPORT
		for (RemoteTable t : parser.getRemoteTablesRead()) {
			addInputTables(getDatabaseTables(remoteLocation(t), t.getTableName()));
		}
		for (RemoteTable t : parser.getRemoteTablesWritten()) {
			addOutputTables(getDatabaseTables(remoteLocation(t), t.getTableName()));
		}
		for (RemoteTable t : parser.getRemoteTablesCreated()) {
			addCreateTables(getDatabaseTables(remoteLocation(t), t.getTableName()));
		}
	}
	
	private static DatabaseLocation remoteLocation(RemoteTable t) {
		return DatabaseLocationResolver.remoteLocation(t.getType(), t.getConnection(), t.isConnectionName(), t.getUser());
	}
	
	/**
	 * tExasolBulkExec importing from Exasol, Oracle or a JDBC database: the source table
	 * (SOURCE_SCHEMA_DB and SOURCE_TABLE) or the own select (SOURCE_QUERY) is read in the remote database.
	 */
	private void analyseExasolRemoteImport(Component c) throws Exception {
		DatabaseLocation location = databaseLocationResolver.resolveExasolRemoteImport(c);
		if (location == null) {
			return; // import from a file
		}
		if ("true".equals(c.getComponentValueByName("USE_SELF_DEFINED_SELECT"))) {
			String query = c.getComponentValueByName("SOURCE_QUERY");
			if (isNotEmpty(query)) {
				analyseQuery(location, query);
			}
		} else {
			String table = c.getComponentValueByName("SOURCE_TABLE");
			if (isNotEmpty(table)) {
				table = contextVarResolver.replace(table);
				String schema = c.getComponentValueByName("SOURCE_SCHEMA_DB");
				if (isNotEmpty(schema)) {
					schema = contextVarResolver.replace(schema).replace("\"", "").trim();
					if (table.contains(".") == false) {
						table = schema + "." + table.replace("\"", "").trim();
					}
				}
				addInputTables(getDatabaseTables(location, table));
			}
		}
	}
	
	/**
	 * @return the tables of the parameter configured with the key or null if the key is not configured,
	 * its condition is not met or the parameter is empty
	 */
	private List<DatabaseTable> getConfiguredTables(Component c, String key, boolean output) throws Exception {
		String attrName = getActiveProperty(c, key);
		if (attrName == null) {
			return null;
		}
		String tableName = c.getComponentValueByName(attrName);
		if (tableName == null || tableName.replace("\"", "").trim().isEmpty()) {
			return null;
		}
		String cleanName = contextVarResolver.replace(tableName);
		return getDatabaseTables(getDatabaseLocation(c, output), cleanName);
	}
	
	/**
	 * Like getProperty but returns null if the condition key_IF or key_IF_NOT is not met.
	 * A condition with a parameter the component does not have decides nothing.
	 * A condition is a parameter (true if its value is true) or parameter=value1|value2 (true if the value is one of them),
	 * several conditions can be combined with " and ".
	 * Several parameter names can be given separated by comma as everywhere (the first with a value is used).
	 */
	private String getActiveProperty(Component c, String key) throws Exception {
		String attrName = getProperty(c, key);
		if (attrName == null) {
			return null;
		}
		String condition = getProperty(c, key + "_IF");
		if (condition != null && Boolean.FALSE.equals(isConditionMet(c, condition))) {
			return null;
		}
		condition = getProperty(c, key + "_IF_NOT");
		if (condition != null && Boolean.TRUE.equals(isConditionMet(c, condition))) {
			return null;
		}
		return attrName;
	}
	
	/**
	 * @return true or false, null if a check box of the condition does not exist (older component versions):
	 * then the condition decides nothing. A missing parameter compared with values (param=V1|V2) is false.
	 */
	private Boolean isConditionMet(Component c, String condition) throws Exception {
		// all parts combined with " and " must be met
		String[] parts = condition.split("\\s+(?i:and)\\s+");
		if (parts.length > 1) {
			boolean result = true;
			for (String part : parts) {
				Boolean met = isConditionMet(c, part.trim());
				if (met == null) {
					return null;
				}
				result = result && met;
			}
			return result;
		}
		String param = condition;
		String[] expectedValues = new String[] {"true"};
		int pos = condition.indexOf('=');
		if (pos > 0) {
			param = condition.substring(0, pos);
			expectedValues = condition.substring(pos + 1).split("\\|");
		}
		String value = c.getComponentValueByName(param);
		if (value == null) {
			// a missing check box decides nothing (older component versions),
			// a missing value is none of the expected values (e.g. TABLE_ACTION defaults to NONE)
			return pos > 0 ? Boolean.FALSE : null;
		}
		value = value.replace("\"", "").trim();
		for (String expected : expectedValues) {
			if (expected.trim().equalsIgnoreCase(value)) {
				return true;
			}
		}
		return false;
	}
	
	private static DatabaseTable createTable(DatabaseLocation location, String tableName) {
		return location.createTable(tableName);
	}
	
	/**
	 * @return true if the table name (context variables already replaced, quotes removed) is still a Java expression:
	 * a method call, a cast or a concatenation, e.g. ((String)globalMap.get("name")) or "t_" + i
	 */
	static boolean isJavaExpression(String tableName) {
		return tableName.indexOf('(') >= 0 || tableName.indexOf('+') >= 0 || tableName.toLowerCase().contains("globalmap");
	}

	private List<DatabaseTable> getDatabaseTables(DatabaseLocation location, String tableName) {
		// quoted identifiers: "T", \"T\" (Java escaped), `t` (MySQL), [t] (MSSQL)
		tableName = SQLCodeUtil.cleanupEnclosures(tableName.replace("\\\"", "\""));
		List<DatabaseTable> list = new ArrayList<>();
		if (isJavaExpression(tableName)) {
			// the name is computed at runtime (e.g. from globalMap): kept as written, not split into database, schema and table
			list.add(location.createTableAsWritten(tableName.trim()));
			return list;
		}
		if (tableSeparator != null) {
			String[] names = tableName.split(tableSeparator);
			for (String name : names) {
				if (name != null && name.trim().isEmpty() == false) {
					if (location.getSchema() != null && name.contains(".") == false) {
						name = location.getSchema() + "." + name;
					}
					list.add(createTable(location, name));
				}
			}
		}
		return list;
	}
	
	private void addInputTable(DatabaseTable t) {
		if (listInputTables.contains(t) == false) {
			listInputTables.add(t);
		}
	}
	
	private void addInputTables(List<DatabaseTable> list) {
		for (DatabaseTable t : list) {
			if (listInputTables.contains(t) == false) {
				listInputTables.add(t);
			}
		}
	}
	
	private void addOutputTable(DatabaseTable t) {
		if (listOutputTables.contains(t) == false) {
			listOutputTables.add(t);
		}
	}
	
	private void addOutputTables(List<DatabaseTable> list) {
		for (DatabaseTable t : list) {
			if (listOutputTables.contains(t) == false) {
				listOutputTables.add(t);
			}
		}
	}
	
	private static void addTables(List<DatabaseTable> target, List<DatabaseTable> list) {
		for (DatabaseTable t : list) {
			if (target.contains(t) == false) {
				target.add(t);
			}
		}
	}
	
	private void addCreateTable(DatabaseTable t) {
		if (listCreateTables.contains(t) == false) {
			listCreateTables.add(t);
		}
	}
	
	private void addCreateTables(List<DatabaseTable> list) {
		for (DatabaseTable t : list) {
			if (listCreateTables.contains(t) == false) {
				listCreateTables.add(t);
			}
		}
	}
	
	private Component getReferencedConnectionComponent(Component c, boolean output) throws Exception {
		String attr = getProperty(c, output ? "TARGET_CONN" : "SOURCE_CONN");
		if (attr != null) {
			String uniqueIdConn = c.getComponentValueByName(attr);
			if (uniqueIdConn != null) {
				Component cc = job.getComponent(uniqueIdConn);
				if (cc == null) {
					throw new Exception("Connection component " + uniqueIdConn + " used by " + c + " does not exist in job: " + job.getJobName());
				}
				return cc;
			}
		}
		return null;
	}

	private String getValue(Component dbComponent, String propertyName) throws Exception {
		String attr = getProperty(dbComponent, propertyName);
		if (attr != null) {
			String value = dbComponent.getComponentValueByName(attr);
			if (value != null) {
				value = contextVarResolver.replace(value).replace("\"", "").replace(ContextVarResolver.PLACEHOLDER, "%");
				if (value.trim().isEmpty() == false) {
					return value.trim();
				}
			}
		}
		return null;
	}
	
	/**
	 * Host, database and default schema of the tables of a component.
	 * Follows the referenced connection component if the component uses one.
	 * @param c the component
	 * @param output true if the component writes (uses TARGET_CONN), false if it reads (uses SOURCE_CONN)
	 */
	private DatabaseLocation getDatabaseLocation(Component c, boolean output) throws Exception {
		if (c == null) {
			throw new Exception("component cannot be null");
		}
		boolean useAlwaysConnection = "true".equals(getProperty(c, "USE_ALWAYS_CONN"));
		String attr = getProperty(c, "USE_EXISTING_CONNECTION");
		if (attr == null) {
			attr = "USE_EXISTING_CONNECTION";
		}
		boolean useExternalConnection = useAlwaysConnection || "true".equals(c.getComponentValueByName(attr));
		if (useExternalConnection == false && "true".equals(getProperty(c, "USE_CONN_IF_SET"))) {
			// components without a check box: a connection component is used as soon as it is set
			String connAttr = getProperty(c, output ? "TARGET_CONN" : "SOURCE_CONN");
			if (connAttr != null) {
				String connValue = c.getComponentValueByName(connAttr);
				useExternalConnection = connValue != null && connValue.replace("\"", "").trim().isEmpty() == false;
			}
		}
		if (useExternalConnection) {
			Component cc = getReferencedConnectionComponent(c, output);
			if (cc == null) {
				// the connection component is not configured for this component (e.g. tCreateTable with an unsupported database type)
				return DatabaseLocation.legacy(null, null);
			}
			return getDatabaseLocation(cc, output);
		}
		String dbType = getProperty(c, "DB_TYPE");
		if (DatabaseLocationResolver.SNOWFLAKE.equals(dbType)) {
			// parameter names differ between connection and other components, they are configured
			return new DatabaseLocation(getValue(c, "HOST"), getValue(c, "DBNAME"), getValue(c, "SCHEMA"));
		} else if (DatabaseLocationResolver.SAP.equals(dbType)) {
			// the SAP system id is the database (the parameter depends on the server type, VARIANT_PARAM), SAP tables have no schema
			return new DatabaseLocation(getValue(c, "HOST"), getValue(c, "DBNAME"), null);
		} else if (dbType != null) {
			return databaseLocationResolver.resolve(c, dbType, getProperty(c, "JDBC_URL"));
		}
		// DBNAME is not a field of its own here, it becomes part of the table name
		String database = getValue(c, "DBNAME");
		String schema = getValue(c, "SCHEMA");
		String dbSchema = database;
		if (schema != null) {
			dbSchema = (dbSchema != null ? dbSchema + "." : "") + schema;
		}
		String host = getValue(c, "HOST");
		if (host != null) {
			// a JDBC URL becomes the part after //
			int posSlash = host.indexOf("//");
			if (posSlash > 0) {
				host = host.substring(posSlash + 2);
			}
		}
		return DatabaseLocation.legacy(host, dbSchema);
	}

	public List<DatabaseTable> getListInputTables() {
		return listInputTables;
	}

	public List<DatabaseTable> getListOutputTables() {
		return listOutputTables;
	}

	public List<DatabaseTable> getListCreateTables() {
		return listCreateTables;
	}

	/**
	 * @return the tables dropped: DROP TABLE in SQL, table action drop and create of a component
	 */
	public List<DatabaseTable> getListDropTables() {
		return listDropTables;
	}

}
