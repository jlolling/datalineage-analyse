package de.jlo.analyse.talend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import de.jlo.analyse.DatabaseLocation;

public class TestJdbcUrlParser {

	private DatabaseLocation check(String url, String expectedHost, String expectedDatabase, String expectedSchema) {
		DatabaseLocation loc = JdbcUrlParser.parse(url);
		assertEquals("host of " + url, expectedHost, loc.getHost());
		assertEquals("database of " + url, expectedDatabase, loc.getDatabase());
		assertEquals("schema of " + url, expectedSchema, loc.getSchema());
		return loc;
	}

	private void checkOracle(String url, String expectedHost, String expectedDatabase) {
		DatabaseLocation loc = JdbcUrlParser.parseOracle(url);
		assertEquals("host of " + url, expectedHost, loc.getHost());
		assertEquals("database of " + url, expectedDatabase, loc.getDatabase());
		assertNull(loc.getSchema());
		// the generic parser must give the same
		check(url, expectedHost, expectedDatabase, null);
	}

	@Test
	public void testOracleSid() {
		checkOracle("jdbc:oracle:thin:@orahost:1521:ORCL", "orahost", "ORCL");
	}

	@Test
	public void testOracleServiceName() {
		checkOracle("jdbc:oracle:thin:@//orahost:1521/dwh.example.com", "orahost", "dwh.example.com");
		checkOracle("jdbc:oracle:thin:@orahost:1521/DWH?oracle.net.ssl_version=1.2", "orahost", "DWH");
		checkOracle("jdbc:oracle:thin:@orahost/DWH", "orahost", "DWH");
	}

	@Test
	public void testOracleUserInUrl() {
		checkOracle("jdbc:oracle:thin:scott/ti@ger@orahost:1521/DWH", "orahost", "DWH");
	}

	@Test
	public void testOracleDescription() {
		checkOracle("jdbc:oracle:thin:@(DESCRIPTION=(ADDRESS_LIST=(ADDRESS=(PROTOCOL=TCP)(HOST=node1)(PORT=1521))(ADDRESS=(PROTOCOL=TCP)(HOST=node2)(PORT=1521)))(CONNECT_DATA=(SERVICE_NAME = DWH)))", "node1", "DWH");
		checkOracle("jdbc:oracle:thin:@(DESCRIPTION=(ADDRESS=(PROTOCOL=TCP)(HOST=orahost)(PORT=1521))(CONNECT_DATA=(SID=ORCL)))", "orahost", "ORCL");
	}

	@Test
	public void testOracleTnsAlias() {
		checkOracle("jdbc:oracle:oci:/@talend", null, "talend");
		checkOracle("jdbc:oracle:thin:@dwh_tns", null, "dwh_tns");
	}

	@Test
	public void testEmpty() {
		check(null, null, null, null);
		check("jdbc:oracle:thin:", null, null, null);
	}

	@Test
	public void testMysql() {
		DatabaseLocation loc = check("jdbc:mysql://myhost:3306/erp?useSSL=false", "myhost", "erp", null);
		assertTrue(loc.isSchemaIsDatabase());
		check("jdbc:mariadb://user:pw@mariahost/shop", "mariahost", "shop", null);
		check("jdbc:mysql://myhost:3306", "myhost", null, null);
	}

	@Test
	public void testPostgresql() {
		check("jdbc:postgresql://pghost:5432/dwh", "pghost", "dwh", "public");
		check("jdbc:postgresql://pghost/dwh?currentSchema=core&ssl=true", "pghost", "dwh", "core");
		check("jdbc:redshift://cluster.example.com:5439/analytics", "cluster.example.com", "analytics", "public");
	}

	@Test
	public void testMssql() {
		check("jdbc:sqlserver://sqlhost:1433;databaseName=Sales;encrypt=false", "sqlhost", "Sales", "dbo");
		check("jdbc:sqlserver://sqlhost\\SQLEXPRESS;database=Sales", "sqlhost", "Sales", "dbo");
		check("jdbc:jtds:sqlserver://sqlhost:1433/Sales;instance=X", "sqlhost", "Sales", "dbo");
	}

	@Test
	public void testDb2() {
		check("jdbc:db2://db2host:50000/SAMPLE", "db2host", "SAMPLE", null);
	}

	@Test
	public void testExasol() {
		check("jdbc:exa:10.0.0.11..13:8563;schema=STAGE;encryption=0", "10.0.0.11..13", null, "STAGE");
	}

	@Test
	public void testHana() {
		check("jdbc:sap://127.0.0.2:30015", "127.0.0.2", null, null);
		check("jdbc:sap://hanahost:30015/?databaseName=HXE&currentschema=SAPSR3", "hanahost", "HXE", "SAPSR3");
	}

	@Test
	public void testSnowflake() {
		check("jdbc:snowflake://acc.snowflakecomputing.com/?db=DWH&schema=CORE&warehouse=W", "acc.snowflakecomputing.com", "DWH", "CORE");
	}

}
