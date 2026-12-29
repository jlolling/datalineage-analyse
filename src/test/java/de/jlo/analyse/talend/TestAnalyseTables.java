package de.jlo.analyse.talend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import de.jlo.analyse.DatabaseTable;
import de.jlo.analyse.TestUtil;

public class TestAnalyseTables {
	
	private String projectRoot = TestUtil.getWorkDir() + "src/test/resources/TEST"; // set this to your Talend project root dir 

	@Test
	public void testAnalyseTables() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		project.setDefaultContext("production,Default");
		String testJobName = "test_child_job1";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 1;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
	}

	@Test
	public void testAnalyseTables2() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		project.setDefaultContext("production,Default");
		String testJobName = "L_S_206_DKH_PRC_Nettopreise";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 10;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listCreateTables = a.getListCreateTables();
		for (DatabaseTable t : listCreateTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listCreateTables.size();
		assertEquals("Number create tables wrong", expected, actual);
	}

	@Test
	public void testAnalyseTables3() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		project.setDefaultContext("production,Default");
		String testJobName = "L_S_218_DKG_SAP_KLOE_AVEKONV2_one_KSCHL";
		Job testJob = project.getLatestJob(testJobName);
		testJob.addReplaceContextVariable("kschl", "Z000");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 3;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listCreateTables = a.getListCreateTables();
		for (DatabaseTable t : listCreateTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listCreateTables.size();
		assertEquals("Number create tables wrong", expected, actual);
	}

	@Test
	public void testAnalyseTablesWithJDBC() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		project.setDefaultContext("production,Default");
		String testJobName = "L_D_020_LOAD_DIMENSION_MATERIAL";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 12;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
	}

	@Test
	public void testAnalyseTableTransfer() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		String testJobName = "test_table_transfer";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 1;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
	}
	
	@Test
	public void testAnalyseTableTransfer2() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		String testJobName = "L_L_013_VehiclePosition_PARCON_DTGPS_PS";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 2;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		expected = 1;
		actual = listOutputTables.size();
		assertEquals("Number written tables wrong", expected, actual);
	}

	@Test
	public void testAnalyseSAPRFCTableInputMessageServer() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		String testJobName = "test_sap_rfc_ms";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 1;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		// the SAP system id (SYSTEMID of the connection) is the database
		String expectedName = "127.0.0.1/ke4:vbak";
		String actualName = listInputTables.get(0).toString();
		assertEquals("Table name wrong", expectedName, actualName);
		System.out.println("--------------------------");
	}

	@Test
	public void testAnalyseSAPRFCTableInputAppServer() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		String testJobName = "test_sap_rfc_as";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		int expected = 1;
		int actual = listInputTables.size();
		assertEquals("Number read tables wrong", expected, actual);
		// application server: R3NAME is the database, not the hidden SYSTEMID
		String expectedName = "127.0.0.1/ke5:vbap";
		String actualName = listInputTables.get(0).toString();
		assertEquals("Table name wrong", expectedName, actualName);
		System.out.println("--------------------------");
	}

	@Test
	public void testAnalyseOracleTables() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		String testJobName = "test_oracle_tables";
		Job testJob = project.getLatestJob(testJobName);
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> listInputTables = a.getListInputTables();
		for (DatabaseTable t : listInputTables) {
			System.out.println(t);
		}
		assertEquals("Number read tables wrong", 4, listInputTables.size());
		// SID connection, schema is the user, database from context
		assertTrue(listInputTables.contains(new DatabaseTable("orahost1", "ORCL", "SCOTT.EMP")));
		assertTrue(listInputTables.contains(new DatabaseTable("orahost1", "ORCL", "HR.DEPT")));
		assertTrue(listInputTables.contains(new DatabaseTable("orahost1", "ORCL", "SCOTT.BONUS")));
		// OCI: only the TNS alias is known
		assertTrue(listInputTables.contains(new DatabaseTable(null, "TNS_STAGE", "IMPORT.T_RAW")));
		DatabaseTable emp = listInputTables.get(listInputTables.indexOf(new DatabaseTable("orahost1", "ORCL", "SCOTT.EMP")));
		assertEquals("orahost1", emp.getDatabaseHost());
		assertEquals("orcl", emp.getDatabaseName());
		assertEquals("scott.emp", emp.getTableName());
		assertEquals("orahost1/orcl:scott.emp", emp.toString());
		System.out.println("--------------------------");
		List<DatabaseTable> listOutputTables = a.getListOutputTables();
		for (DatabaseTable t : listOutputTables) {
			System.out.println(t);
		}
		assertEquals("Number written tables wrong", 3, listOutputTables.size());
		// custom URL with DESCRIPTION
		assertTrue(listOutputTables.contains(new DatabaseTable("orarac", "DWH", "DWH_CORE.FACT_SALES")));
		assertTrue(listOutputTables.contains(new DatabaseTable("orarac", "DWH", "DWH_CORE.DIM_BONUS")));
		assertTrue(listOutputTables.contains(new DatabaseTable(null, "TNS_STAGE", "STAGE.T_LOAD")));
	}

	private static void assertContains(List<DatabaseTable> list, String host, String database, String table) {
		DatabaseTable expected = new DatabaseTable(host, database, table);
		assertTrue("Missing " + expected + " in " + list, list.contains(expected));
		DatabaseTable actual = list.get(list.indexOf(expected));
		assertEquals(expected.getDatabaseHost(), actual.getDatabaseHost());
		assertEquals(expected.getDatabaseName(), actual.getDatabaseName());
		assertEquals(expected.getTableName(), actual.getTableName());
	}

	@Test
	public void testAnalyseDatabaseTypes() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		Job testJob = project.getLatestJob("test_db_types");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> in = a.getListInputTables();
		List<DatabaseTable> out = a.getListOutputTables();
		in.forEach(System.out::println);
		System.out.println("--------------------------");
		out.forEach(System.out::println);
		// MySQL: database.table, the first part is the database
		assertContains(in, "mysqlhost", "shop", "orders");
		assertContains(in, "mysqlhost", "crm", "customers");
		// MySQL own connection, port in host is removed
		assertContains(out, "mysql2", "stage", "orders_copy");
		// PostgreSQL: default schema public
		assertContains(in, "pghost", "dwh", "public.staging_x");
		assertContains(out, "pghost", "dwh", "core.fact");
		// MSSQL: default schema dbo, database.schema.table sets the database
		assertContains(in, "sqlhost", "sales", "dbo.orders");
		assertContains(in, "sqlhost", "archive", "dbo.oldorders");
		// DB2: without table schema the user is the schema
		assertContains(out, "db2host", "sample", "db2inst1.employee");
		// Exasol: no database
		assertContains(out, "10.0.0.11..13", null, "stage.t1");
		assertContains(in, "exahost", null, "dwh.dim_x");
		assertEquals("Number read tables wrong", 16, in.size());
		// table names computed at runtime (globalMap): kept as written, not split, location of the connection
		assertContains(out, "pghost", "dwh", "((string)globalmap.get(row1.name))");
		assertContains(out, "pghost", "dwh", "job_ + (((integer)globalmap.get(tloop_1_current_iteration)) % 8)");
		assertEquals("Number written tables wrong", 17, out.size());
	}

	@Test
	public void testAnalyseTableTransferUseQuery() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		Job testJob = project.getLatestJob("test_db_types");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> in = a.getListInputTables();
		List<DatabaseTable> out = a.getListOutputTables();
		// USE_QUERY false: the source table, not the query
		assertContains(in, "pghost", "dwh", "public.src_tab");
		assertContains(out, "mysqlhost", "shop", "tgt_tab");
		// USE_QUERY true: the query, not the source table; backup only: no target table
		assertContains(in, "pghost", "dwh", "core.q_src");
		// backup with target table (not backup only), connections of other database types
		assertContains(in, "db2host", "sample", "db2inst1.old_src");
		assertContains(out, "sqlhost", "sales", "dbo.old_tgt");
		// older version without USE_QUERY: the query is used
		assertContains(in, "mysqlhost", "shop", "legacy_q");
		assertContains(out, "mysqlhost", "shop", "legacy_t");
		for (DatabaseTable t : in) {
			assertFalse("hidden value used: " + t, t.getTableName().contains("ignored"));
		}
		for (DatabaseTable t : out) {
			assertFalse("hidden value used: " + t, t.getTableName().contains("ignored"));
		}
	}

	@Test
	public void testAnalyseRedshiftAndSnowflake() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		Job testJob = project.getLatestJob("test_db_types");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> in = a.getListInputTables();
		List<DatabaseTable> out = a.getListOutputTables();
		List<DatabaseTable> created = a.getListCreateTables();
		// Redshift: default schema public
		assertContains(in, "rshost", "analytics", "public.sales");
		assertContains(in, "rshost", "analytics", "mart.dim_d");
		assertContains(out, "rs2", "dwh", "stage.load_t");
		// Snowflake via connection, manual query (table name not used, hidden connection values ignored)
		assertContains(in, "xy12345.eu-central-1", "dwh", "core.orders");
		assertContains(in, "xy12345.eu-central-1", "dwh", "raw.events");
		// Snowflake stored only in the JSON parameter PROPERTIES, no manual query (query not used)
		assertContains(in, "acc2", "db2x", "s2.customers");
		for (DatabaseTable t : in) {
			assertFalse("hidden table name used: " + t, t.getTableName().contains("ignored"));
		}
		// Snowflake output with own connection and table action create
		assertContains(out, "acc3", "db3", "s3.fact");
		assertContains(created, "acc3", "db3", "s3.fact");
		// Snowflake output without table action create
		assertContains(out, "xy12345.eu-central-1", "dwh", "core.fact2");
		assertFalse(created.contains(new DatabaseTable("xy12345.eu-central-1", "dwh", "core.fact2")));
		// Snowflake row
		assertContains(in, "xy12345.eu-central-1", "dwh", "core.stage_x");
		assertContains(out, "xy12345.eu-central-1", "dwh", "core.agg");
		// tCreateTable
		assertContains(created, "xy12345.eu-central-1", "dwh", "core.t_sf");
		assertContains(created, "acc4", "db4", "s4.t_sf2");
		assertContains(created, "rs3", "dwh3", "public.t_rs");
	}

	@Test
	public void testAnalyseCreateTable() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		Job testJob = project.getLatestJob("test_db_types");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> created = a.getListCreateTables();
		created.forEach(System.out::println);
		// Oracle with own connection (service name), schema is the user
		assertContains(created, "orahost2", "dwh", "etl.t_ora");
		// MSSQL via CONNECTION_MSSQL, not via the hidden CONNECTION_MYSQL
		assertContains(created, "sqlhost", "sales", "dbo.t_ms");
		// MySQL via CONNECTION_MYSQL
		assertContains(created, "mysqlhost", "shop", "t_my");
		// Exasol with own connection, schema from SCHEMA_DB, hidden DBNAME ignored
		assertContains(created, "exa2", null, "stage2.t_exa");
		// DB2 with own connection, schema is the user
		assertContains(created, "db2b", "sample2", "inst2.t_db2");
		// PostgreSQL via CONNECTION_POSTGRE
		assertContains(created, "pghost", "dwh", "public.t_pg");
		// unsupported database type: table without host and database, no error
		assertContains(created, null, null, "t_vertica");
		// output components with a creating TABLE_ACTION
		assertContains(created, "pghost", "dwh", "core.ta_pg");
		assertContains(created, "sqlhost", "sales", "dbo.ta_ms");
		// TRUNCATE, PARALLELIZE (hides TABLE_ACTION) and no TABLE_ACTION at all create nothing
		for (DatabaseTable t : created) {
			assertFalse("not created: " + t, t.getTableName().startsWith("ta_my") || t.getTableName().equals("orders_copy"));
		}
		// MSSQL sp_rename in tMSSqlRow: new name created, old name dropped
		assertContains(created, "sqlhost", "sales", "etl.t_load");
		assertEquals("Number created tables wrong", 14, created.size());
		// DROP_CREATE drops the table as well, CREATE_IF_NOT_EXISTS and CREATE do not
		List<DatabaseTable> dropped = a.getListDropTables();
		assertContains(dropped, "sqlhost", "sales", "dbo.ta_ms");
		assertContains(dropped, "sqlhost", "sales", "etl.t_load_new");
		assertEquals("Number dropped tables wrong", 2, dropped.size());
	}

	@Test
	public void testAnalyseJdbcHostWithoutPort() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		project.setDefaultContext("production,Default");
		Job testJob = project.getLatestJob("L_D_020_LOAD_DIMENSION_MATERIAL");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		// SAP HANA via JDBC URL jdbc:sap://127.0.0.2:30015
		assertContains(a.getListInputTables(), "127.0.0.2", null, "sapsr3.mara");
		// MySQL connection
		assertContains(a.getListOutputTables(), "127.0.0.1", "arbeit", "dim_material");
	}

	@Test
	public void testAnalyseBulkComponents() throws Exception {
		Project project = new Project();
		project.readProject(projectRoot);
		Job testJob = project.getLatestJob("test_bulk_tables");
		AnalyseTables a = new AnalyseTables(testJob);
		a.analyseTables();
		List<DatabaseTable> written = a.getListOutputTables();
		List<DatabaseTable> created = a.getListCreateTables();
		written.forEach(System.out::println);
		// Oracle via connection (schema in the table name), own connection with service name, hidden RAC URL ignored
		assertContains(written, "orahost", "orcl", "stage.t_ora_bulk");
		assertContains(written, "orahost3", "svc3", "etl.t_ora_ob");
		// MySQL via connection, tMysqlOutputBulkExec has only own settings
		assertContains(written, "mysqlhost", "shop", "bulk_my");
		assertContains(written, "mysql9", "load", "bulk_my2");
		// PostgreSQL with schema and default schema public
		assertContains(written, "pg9", "dwh9", "stage.bulk_pg");
		assertContains(written, "pg9", "dwh9", "public.bulk_pg2");
		// MSSQL bulk components name the schema DB_SCHEMA, default dbo
		assertContains(written, "sql9", "sales9", "etl.bulk_ms");
		assertContains(written, "sql9", "sales9", "dbo.bulk_ms2");
		// Exasol
		assertContains(written, "exa9", null, "stage9.bulk_exa");
		// tMSSqlBulkExec with action EXPORT writes no table
		assertEquals("Number written tables wrong", 16, written.size());
		// created: action on table creates, not with TRUNCATE, NONE, parallel execution or EXPORT
		assertContains(created, "orahost", "orcl", "stage.t_ora_bulk");
		assertContains(created, "mysql9", "load", "bulk_my2");
		assertContains(created, "pg9", "dwh9", "public.bulk_pg2");
		assertContains(created, "sql9", "sales9", "etl.bulk_ms");
		assertContains(created, "exa9", null, "stage9.bulk_exa");
		assertEquals("Number created tables wrong", 6, created.size());
		// dropped: DROP_CREATE and DROP_IF_EXISTS_AND_CREATE
		List<DatabaseTable> dropped = a.getListDropTables();
		assertContains(dropped, "mysql9", "load", "bulk_my2");
		assertContains(dropped, "exa9", null, "stage9.bulk_exa");
		assertEquals("Number dropped tables wrong", 2, dropped.size());
		// Exasol IMPORT and EXPORT statements (tExasolRow): local tables in Exasol, remote tables with their location
		assertContains(written, "exa9", null, "stage9.imp_rows");
		assertContains(written, "pgrem", "rep", "public.rep_fact");
		assertContains(created, "pgrem", "rep", "public.rep_fact");
		// sources of the remote imports of tExasolBulkExec
		List<DatabaseTable> read = a.getListInputTables();
		read.forEach(System.out::println);
		// Exasol: host without port, schema from SOURCE_SCHEMA_DB, hidden query ignored
		assertContains(read, "exasrc", null, "raw.events");
		// Oracle: own select, default schema is the remote user, hidden table and JDBC URL ignored
		assertContains(read, "orasrc", "srcsvc", "app.orders");
		assertContains(read, "orasrc", "srcsvc", "hr.emp");
		// JDBC (MySQL): database from the URL
		assertContains(read, "mysrc", "shopdb", "items");
		// existing connection of Exasol: only its name is known, hidden JDBC URL ignored
		assertContains(read, null, null, "s1.t1");
		// import from a file reads no table
		// IMPORT FROM ORA: default schema is the remote user; EXPORT reads the local table
		assertContains(read, "orarem", "remsvc", "scott.emp");
		assertContains(read, "exa9", null, "dwh.fact");
		assertEquals("Number read tables wrong", 7, read.size());
	}

}
