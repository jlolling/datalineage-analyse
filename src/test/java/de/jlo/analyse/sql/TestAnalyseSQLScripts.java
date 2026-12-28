package de.jlo.analyse.sql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import de.jlo.analyse.TestUtil;

public class TestAnalyseSQLScripts {

	private static final String DIR = TestUtil.getWorkDir() + "src/test/resources/sqlscripts";

	private static List<String> rows(AnalyseSQLScripts a) {
		List<String> rows = new ArrayList<>();
		while (a.next()) {
			AnalyseSQLScripts.ScriptTable t = a.getCurrentTable();
			rows.add(new File(t.getScript()).getName() + "|" + t.getDatabase() + "|" + t.getSchema() + "|" + t.getTableName() + "|" + t.getIoType());
		}
		return rows;
	}

	@Test
	public void testFolder() throws Exception {
		AnalyseSQLScripts a = new AnalyseSQLScripts(DIR);
		a.setDefaultDatabase("DWH_DB");
		a.setDefaultSchema("public");
		a.analyse();
		// *.sql (case ignored), no sub folders, sorted by path; notes.txt is no script
		assertEquals(3, a.getCountScripts());
		List<String> rows = rows(a);
		assertEquals("[cleanup.SQL|dwh_db|stage|orders|write, "
				+ "cleanup.SQL|dwh_db|stage|orders_old|drop, "
				+ "load_orders.sql|dwh_db|stage|orders|read, "
				+ "load_orders.sql|dwh_db|public|customers|read, "
				+ "load_orders.sql|dwh_db|dwh|orders|read, "
				+ "load_orders.sql|dwh_db|dwh|orders|write, "
				+ "load_orders.sql|archive|dbo|orders_2025|write, "
				+ "load_orders.sql|archive|dbo|orders_2025|create]", rows.toString());
		assertEquals(0, a.getErrors().size());
	}

	@Test
	public void testFolderWithSubFoldersAndPattern() throws Exception {
		AnalyseSQLScripts a = new AnalyseSQLScripts(DIR);
		a.setIncludeSubFolders(true);
		a.setFilePattern("report*.sql");
		a.analyse();
		assertEquals(1, a.getCountScripts());
		List<String> rows = rows(a);
		assertEquals("[report.sql|null|dwh|orders|read, report.sql|null|mart|sales|write]", rows.toString());
	}

	@Test
	public void testOneFileMysql() throws Exception {
		AnalyseSQLScripts a = new AnalyseSQLScripts(DIR + "/load_orders.sql");
		a.setSchemaIsDatabase(true);
		a.setDefaultDatabase("shop");
		a.analyse();
		assertEquals(1, a.getCountScripts());
		List<String> rows = rows(a);
		// database.table, no schema; archive.dbo.orders_2025: the leading parts stay in the database
		assertTrue(rows.toString(), rows.contains("load_orders.sql|stage|null|orders|read"));
		assertTrue(rows.toString(), rows.contains("load_orders.sql|shop|null|customers|read"));
		assertTrue(rows.toString(), rows.contains("load_orders.sql|archive.dbo|null|orders_2025|create"));
	}

	@Test
	public void testMissingPath() throws Exception {
		AnalyseSQLScripts a = new AnalyseSQLScripts(DIR + "/not_existing");
		try {
			a.analyse();
			throw new AssertionError("Exception expected");
		} catch (java.io.IOException e) {
			assertTrue(e.getMessage().contains("not_existing"));
		}
	}

	@Test
	public void testDieOnErrorFalse() throws Exception {
		AnalyseSQLScripts a = new AnalyseSQLScripts(DIR + "/load_orders.sql");
		a.setEncoding("NOT-AN-ENCODING");
		a.setDieOnError(false);
		a.analyse();
		assertEquals(1, a.getCountScripts());
		assertEquals(1, a.getErrors().size());
		assertTrue(a.getErrorMessage().contains("load_orders.sql"));
		assertEquals(0, a.getTables().size());
	}

}
