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
import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;
import de.jlo.talendcomp.javajet.mock.FakeProcess;

/**
 * Generates the job code of tAnalyseTalendJobs, compiles it and runs it against the test project
 * src/test/resources/TEST. The frame class provides the row structs and collects the rows of both flows.
 */
public class TestTemplatesGenerated {

	private static final String PROJECT_DIR = TestUtil.getWorkDir() + "src/test/resources/TEST";

	private static class Job {
		JetComponent component = JetComponent.load(Paths.get("src/main/components/tAnalyseTalendJobs"));
		FakeProcess process = new FakeProcess("analyse_job");
		FakeNode node = process.addNode(component.createNode("tAnalyseTalendJobs_1"));

		Job(boolean connectTables, boolean connectJobChain) {
			node.setParam("PROJECT_DIR", "\"" + PROJECT_DIR.replace("\\", "/") + "\"");
			if (connectTables) {
				FakeConnection.connect(node, new FakeNode("tLogRow_1", "tLogRow"), "tables", EConnectionType.FLOW_MAIN, "TABLES");
			}
			if (connectJobChain) {
				FakeConnection.connect(node, new FakeNode("tLogRow_2", "tLogRow"), "chain", EConnectionType.FLOW_MAIN, "JOB_CHAIN");
			}
		}

		JetComponent contextComponent = null;
		FakeNode contextNode = null;
		String[][] contextRows = null;

		/**
		 * Adds a subjob tFixedFlowInput -> tAnalyseTalendJobsContext before the analysis and selects it in the analysis.
		 */
		void useContextValues(String... nameValues) {
			contextComponent = JetComponent.load(Paths.get("src/main/components/tAnalyseTalendJobsContext"));
			contextNode = process.addNode(contextComponent.createNode("tAnalyseTalendJobsContext_1"));
			FakeNode source = process.addNode(new FakeNode("tFixedFlowInput_1", "tFixedFlowInput"));
			source.setSchema(new FakeMetadataTable("ctx").addColumn("key", "id_String").addColumn("value", "id_String"));
			FakeConnection.connect(source, contextNode, "ctx", EConnectionType.FLOW_MAIN);
			contextNode.setParam("NAME_COLUMN", "key");
			contextNode.setParam("VALUE_COLUMN", "value");
			contextRows = new String[nameValues.length / 2][];
			for (int i = 0; i < contextRows.length; i++) {
				contextRows[i] = new String[] {nameValues[2 * i], nameValues[2 * i + 1]};
			}
			node.setParam("USE_CONTEXT_VALUES", true);
			node.setParam("CONTEXT_COMPONENT", "tAnalyseTalendJobsContext_1");
		}

		String begin() {
			return component.generate(JetComponent.BEGIN, node);
		}

		private String contextSubjob() {
			if (contextComponent == null) {
				return "";
			}
			StringBuilder sb = new StringBuilder("{\nctxStruct ctx = null;\n");
			sb.append(contextComponent.generate(JetComponent.BEGIN, contextNode)).append("\n");
			for (String[] r : contextRows) {
				sb.append("ctx = new ctxStruct(); ctx.key = ").append(r[0] == null ? "null" : "\"" + r[0] + "\"")
					.append("; ctx.value = ").append(r[1] == null ? "null" : "\"" + r[1] + "\"").append(";\n");
				sb.append(contextComponent.generate(JetComponent.MAIN, contextNode)).append("\n");
			}
			sb.append(contextComponent.generate(JetComponent.END, contextNode)).append("\n}\n");
			return sb.toString();
		}

		/**
		 * Compiles the generated code in a frame and runs it.
		 * @return rows "T|JOB_NAME|SCHEMA.TABLE_NAME|DATABASE|LOCATION|IO_TYPE" and "C|PARENT_JOB|CHILD_JOB"
		 */
		@SuppressWarnings("unchecked")
		List<String> run(Map<String, Object> globalMap) throws Exception {
			String className = "AnalyseJob" + System.nanoTime();
			String src = "package jobgen;\n"
					+ "import java.util.List;\n"
					+ "public class " + className + " implements java.util.function.Function<java.util.Map<String, Object>, java.util.List<String>> {\n"
					+ "public static class tablesStruct { public String JOB_NAME; public String DATABASE; public String SCHEMA; public String TABLE_NAME; public String LOCATION; public String IO_TYPE; }\n"
					+ "public static class chainStruct { public String PARENT_JOB; public String CHILD_JOB; }\n"
					+ "public static class ctxStruct { public String key; public String value; }\n"
					+ "public java.util.List<String> apply(java.util.Map<String, Object> globalMap) {\n"
					+ "try { return run(globalMap); } catch (Exception e) { throw new RuntimeException(e); }\n}\n"
					+ "private java.util.List<String> run(java.util.Map<String, Object> globalMap) throws Exception {\n"
					+ "java.util.List<String> result = new java.util.ArrayList<>();\n"
					+ contextSubjob()
					+ "tablesStruct tables = null;\nchainStruct chain = null;\n"
					+ begin() + "\n"
					+ "if (tables != null) { result.add(\"T|\" + tables.JOB_NAME + \"|\" + (tables.SCHEMA != null ? tables.SCHEMA + \".\" : \"\") + tables.TABLE_NAME + \"|\" + tables.DATABASE + \"|\" + tables.LOCATION + \"|\" + tables.IO_TYPE); }\n"
					+ "if (chain != null) { result.add(\"C|\" + chain.PARENT_JOB + \"|\" + chain.CHILD_JOB); }\n"
					+ component.generate(JetComponent.END, node) + "\n"
					+ "return result;\n}\n}\n";
			return ((Function<Map<String, Object>, List<String>>) new JavaSourceCompiler()
					.compile("jobgen." + className, src).getDeclaredConstructor().newInstance()).apply(globalMap);
		}
	}

	@Test
	public void testBothFlows() throws Exception {
		Job job = new Job(true, true);
		job.node.setParam("DEFAULT_CONTEXT", "\"production,Default\"");
		Map<String, Object> globalMap = new HashMap<>();
		List<String> rows = job.run(globalMap);
		// Oracle: SCHEMA is the instance, DATABASE null
		assertTrue(rows.toString(), rows.contains("T|test_oracle_tables|orcl.emp|null|orahost1|read"));
		assertTrue(rows.contains("T|test_oracle_tables|dwh.fact_sales|null|orarac|write"));
		assertTrue(rows.contains("T|test_db_types|t_vertica|null|null|create"));
		assertTrue(rows.contains("C|test_job_chain|test_child_job1"));
		assertTrue(rows.contains("C|test_job_chain|test_child_job2"));
		assertTrue(rows.contains("C|test_child_job1|test_child_job11"));
		long countTables = rows.stream().filter(r -> r.startsWith("T|")).count();
		long countChain = rows.stream().filter(r -> r.startsWith("C|")).count();
		assertEquals(3, countChain);
		assertEquals(Integer.valueOf((int) countTables), globalMap.get("tAnalyseTalendJobs_1_TABLES_NB_LINE"));
		assertEquals(Integer.valueOf(3), globalMap.get("tAnalyseTalendJobs_1_JOB_CHAIN_NB_LINE"));
		assertEquals(Integer.valueOf(14), globalMap.get("tAnalyseTalendJobs_1_NB_JOBS"));
		assertEquals(Integer.valueOf(0), globalMap.get("tAnalyseTalendJobs_1_NB_ERRORS"));
		assertNull(globalMap.get("tAnalyseTalendJobs_1_ERROR_MESSAGE"));
	}

	@Test
	public void testOnlyJobChainAndJobNameFilter() throws Exception {
		Job job = new Job(false, true);
		job.node.setParam("JOB_NAME_PATTERN", "\"^test_job_chain$\"");
		String begin = job.begin();
		assertFalse("no TABLES flow, no tables struct", begin.contains("tablesStruct"));
		assertTrue(begin.contains("setJobNamePattern(\"^test_job_chain$\")"));
		Map<String, Object> globalMap = new HashMap<>();
		List<String> rows = job.run(globalMap);
		assertEquals(2, rows.size());
		assertTrue(rows.contains("C|test_job_chain|test_child_job1"));
		assertTrue(rows.contains("C|test_job_chain|test_child_job2"));
		assertEquals(Integer.valueOf(1), globalMap.get("tAnalyseTalendJobs_1_NB_JOBS"));
		assertEquals(Integer.valueOf(0), globalMap.get("tAnalyseTalendJobs_1_TABLES_NB_LINE"));
	}

	@Test
	public void testJobNameAndContextValues() throws Exception {
		Job job = new Job(true, true);
		job.node.setParam("JOB_NAME", "\"test_oracle_tables\"");
		job.useContextValues("ora_host", "tmchost", "ora_sid", null, null, "ignored");
		Map<String, Object> globalMap = new HashMap<>();
		List<String> rows = job.run(globalMap);
		assertTrue(rows.toString(), rows.contains("T|test_oracle_tables|orcl.emp|null|tmchost|read"));
		assertTrue(rows.stream().allMatch(r -> r.startsWith("T|test_oracle_tables|")));
		assertEquals(Integer.valueOf(1), globalMap.get("tAnalyseTalendJobs_1_NB_JOBS"));
		assertEquals("rows without name are skipped", Integer.valueOf(2), globalMap.get("tAnalyseTalendJobsContext_1_NB_LINE"));
	}

	@Test
	public void testContextValuesHiddenHaveNoEffect() throws Exception {
		Job job = new Job(true, false);
		job.node.setParam("JOB_NAME", "\"test_oracle_tables\"");
		job.useContextValues("ora_host", "tmchost");
		job.node.setParam("USE_CONTEXT_VALUES", false);
		assertFalse(job.begin().contains("_CONTEXT_VALUES"));
		List<String> rows = job.run(new HashMap<>());
		assertTrue(rows.toString(), rows.contains("T|test_oracle_tables|orcl.emp|null|orahost1|read"));
	}

	@Test
	public void testContextColumnsMissingFail() throws Exception {
		// without the columns the main part does nothing: the analysis must not run silently without the values
		for (String missing : new String[] {"NAME_COLUMN", "VALUE_COLUMN"}) {
			Job job = new Job(true, false);
			job.node.setParam("JOB_NAME", "\"test_oracle_tables\"");
			job.useContextValues("ora_host", "tmchost");
			job.contextNode.setParam(missing, "");
			try {
				job.run(new HashMap<>());
				throw new AssertionError("Exception expected without " + missing);
			} catch (RuntimeException e) {
				String message = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
				assertTrue(message, message.startsWith("tAnalyseTalendJobsContext_1: no column with the"));
			}
		}
	}

	@Test
	public void testContextComponentNotRunFails() throws Exception {
		Job job = new Job(true, false);
		job.node.setParam("USE_CONTEXT_VALUES", true);
		job.node.setParam("CONTEXT_COMPONENT", "tAnalyseTalendJobsContext_9");
		Map<String, Object> globalMap = new HashMap<>();
		try {
			job.run(globalMap);
			throw new AssertionError("Exception expected");
		} catch (RuntimeException e) {
			String message = (String) globalMap.get("tAnalyseTalendJobs_1_ERROR_MESSAGE");
			assertTrue("ERROR_MESSAGE: " + message, message != null && message.contains("tAnalyseTalendJobsContext_9"));
		}
	}

	@Test
	public void testWrongProjectDirFails() throws Exception {
		Job job = new Job(true, false);
		job.node.setParam("PROJECT_DIR", "\"/not/existing/project\"");
		Map<String, Object> globalMap = new HashMap<>();
		try {
			job.run(globalMap);
			throw new AssertionError("Exception expected");
		} catch (RuntimeException e) {
			String message = (String) globalMap.get("tAnalyseTalendJobs_1_ERROR_MESSAGE");
			assertTrue("ERROR_MESSAGE: " + message, message != null && message.contains("/not/existing/project"));
		}
	}

	@Test
	public void testDieOnErrorDefault() {
		Job job = new Job(true, true);
		assertTrue(job.begin().contains("setDieOnError(true)"));
		job.node.setParam("DIE_ON_ERROR", false);
		assertTrue(job.begin().contains("setDieOnError(false)"));
	}

}
