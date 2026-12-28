package de.jlo.analyse.component;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.Test;
import org.talend.core.model.process.EConnectionType;

import de.jlo.analyse.TestUtil;
import de.jlo.talendcomp.javajet.JavaSourceCompiler;
import de.jlo.talendcomp.javajet.JetComponent;
import de.jlo.talendcomp.javajet.mock.FakeConnection;
import de.jlo.talendcomp.javajet.mock.FakeNode;
import de.jlo.talendcomp.javajet.mock.FakeProcess;

/**
 * Generates the job code of tAnalyseSQLScript, compiles it and runs it against the scripts
 * in src/test/resources/sqlscripts. The frame class provides the row struct and collects the rows.
 */
public class TestTemplatesGeneratedSQLScript {

	private static final String DIR = (TestUtil.getWorkDir() + "src/test/resources/sqlscripts").replace("\\", "/");

	private static class Job {
		JetComponent component = JetComponent.load(Paths.get("src/main/components/tAnalyseSQLScript"));
		FakeProcess process = new FakeProcess("analyse_sql");
		FakeNode node = process.addNode(component.createNode("tAnalyseSQLScript_1"));

		Job(boolean connect) {
			node.setParam("SCRIPT_PATH", "\"" + DIR + "\"");
			if (connect) {
				FakeConnection.connect(node, new FakeNode("tLogRow_1", "tLogRow"), "row1", EConnectionType.FLOW_MAIN, "FLOW");
			}
		}

		String begin() {
			return component.generate(JetComponent.BEGIN, node);
		}

		/**
		 * Compiles the generated code in a frame and runs it.
		 * @return rows "file name|DATABASE|SCHEMA|TABLE_NAME|IO_TYPE"
		 */
		@SuppressWarnings("unchecked")
		List<String> run(Map<String, Object> globalMap) throws Exception {
			String className = "AnalyseSql" + System.nanoTime();
			String src = "package jobgen;\n"
					+ "public class " + className + " implements java.util.function.Function<java.util.Map<String, Object>, java.util.List<String>> {\n"
					+ "public static class row1Struct { public String SCRIPT; public String DATABASE; public String SCHEMA; public String TABLE_NAME; public String IO_TYPE; }\n"
					+ "public java.util.List<String> apply(java.util.Map<String, Object> globalMap) {\n"
					+ "try { return run(globalMap); } catch (Exception e) { throw new RuntimeException(e); }\n}\n"
					+ "private java.util.List<String> run(java.util.Map<String, Object> globalMap) throws Exception {\n"
					+ "java.util.List<String> result = new java.util.ArrayList<>();\n"
					+ "row1Struct row1 = null;\n"
					+ begin() + "\n"
					+ "if (row1 != null) { result.add(new java.io.File(row1.SCRIPT).getName() + \"|\" + row1.DATABASE + \"|\" + row1.SCHEMA + \"|\" + row1.TABLE_NAME + \"|\" + row1.IO_TYPE); }\n"
					+ component.generate(JetComponent.END, node) + "\n"
					+ "return result;\n}\n}\n";
			return ((Function<Map<String, Object>, List<String>>) new JavaSourceCompiler()
					.compile("jobgen." + className, src).getDeclaredConstructor().newInstance()).apply(globalMap);
		}
	}

	@Test
	public void testFolderWithDefaults() throws Exception {
		Job job = new Job(true);
		job.node.setParam("DEFAULT_DATABASE", "\"dwh_db\"");
		job.node.setParam("DEFAULT_SCHEMA", "\"public\"");
		job.node.setParam("INCLUDE_SUB_FOLDERS", true);
		Map<String, Object> globalMap = new HashMap<>();
		List<String> rows = job.run(globalMap);
		assertTrue(rows.toString(), rows.contains("load_orders.sql|dwh_db|public|customers|read"));
		assertTrue(rows.toString(), rows.contains("load_orders.sql|archive|dbo|orders_2025|create"));
		assertTrue(rows.toString(), rows.contains("cleanup.SQL|dwh_db|stage|orders_old|drop"));
		assertTrue(rows.toString(), rows.contains("report.sql|dwh_db|mart|sales|write"));
		assertEquals(10, rows.size());
		assertEquals(Integer.valueOf(4), globalMap.get("tAnalyseSQLScript_1_NB_SCRIPTS"));
		assertEquals(Integer.valueOf(10), globalMap.get("tAnalyseSQLScript_1_NB_LINE"));
		assertEquals(Integer.valueOf(0), globalMap.get("tAnalyseSQLScript_1_NB_ERRORS"));
		assertNull(globalMap.get("tAnalyseSQLScript_1_ERROR_MESSAGE"));
	}

	@Test
	public void testOneFileMysqlWithoutFlow() throws Exception {
		Job job = new Job(false);
		job.node.setParam("SCRIPT_PATH", "\"" + DIR + "/load_orders.sql\"");
		job.node.setParam("SCHEMA_IS_DATABASE", true);
		String begin = job.begin();
		assertFalse("no flow, no struct", begin.contains("row1Struct"));
		assertTrue(begin.contains("setSchemaIsDatabase(true)"));
		assertFalse("empty defaults are not set", begin.contains("setDefaultDatabase"));
		Map<String, Object> globalMap = new HashMap<>();
		job.run(globalMap);
		assertEquals(Integer.valueOf(1), globalMap.get("tAnalyseSQLScript_1_NB_SCRIPTS"));
		assertEquals(Integer.valueOf(6), globalMap.get("tAnalyseSQLScript_1_NB_LINE"));
	}

	@Test
	public void testWrongPathFails() throws Exception {
		Job job = new Job(true);
		job.node.setParam("SCRIPT_PATH", "\"/not/existing/scripts\"");
		Map<String, Object> globalMap = new HashMap<>();
		try {
			job.run(globalMap);
			throw new AssertionError("Exception expected");
		} catch (RuntimeException e) {
			String message = (String) globalMap.get("tAnalyseSQLScript_1_ERROR_MESSAGE");
			assertTrue("ERROR_MESSAGE: " + message, message != null && message.contains("/not/existing/scripts"));
		}
	}

}
