package de.jlo.analyse.talend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * A single job analysed with context values (a task) is analysed with its child jobs,
 * each with the context it gets at runtime. Test project TEST_TASK:
 * test_task_parent calls test_task_child1 (Transmit whole context) and test_task_child2
 * (context prod, Context Param pg_host, pg_db and schema_name, target_table computed at runtime in the parent),
 * test_task_child1 calls test_task_parent again.
 */
public class TestAnalyseChildJobs {

	private final String projectRoot = new File("src/test/resources/TEST_TASK").getAbsolutePath();

	private static List<String> tableRows(AnalyseProject a) {
		List<String> rows = new ArrayList<>();
		for (AnalyseProject.TableUsage t : a.getTables()) {
			rows.add(t.getJobName() + "|" + t.getQualifiedTableName() + "|" + t.getDatabase() + "|" + t.getLocation() + "|" + t.getIoType());
		}
		return rows;
	}

	private static List<String> chainRows(AnalyseProject a) {
		List<String> rows = new ArrayList<>();
		for (AnalyseProject.JobCall c : a.getJobChain()) {
			rows.add(c.getParentJob() + "->" + c.getChildJob());
		}
		return rows;
	}

	@Test
	public void testAllJobsWithOwnContext() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.analyse();
		List<String> rows = tableRows(a);
		assertEquals(3, a.getCountJobs());
		assertEquals(rows.toString(), 4, rows.size());
		assertTrue(rows.toString(), rows.contains("test_task_parent|public.parent_t|parentdb|parenthost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child1|public.child1_t|child1db|child1host|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child2|s_def.child2_t|c2defdb|c2defhost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child2|stage.t_def|c2defdb|c2defhost|write"));
		assertEquals(3, a.getJobChain().size());
	}

	@Test
	public void testTaskWithChildJobs() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("test_task_parent");
		a.setContextValue("pg_host", "taskhost");
		a.analyse();
		List<String> rows = tableRows(a);
		assertEquals("the recursive call of the parent is not analysed again", 3, a.getCountJobs());
		assertEquals(rows.toString(), 4, rows.size());
		assertTrue(rows.toString(), rows.contains("test_task_parent|public.parent_t|parentdb|taskhost|read"));
		// whole context: pg_host of the parent (the task value), pg_db of the child
		assertTrue(rows.toString(), rows.contains("test_task_child1|public.child1_t|child1db|taskhost|read"));
		// context prod, pg_host and pg_db from Context Param; schema_name (globalMap) and target_table (flow column)
		// are filled in the parent at runtime: as written, globalMap in SQL as XXX
		assertTrue(rows.toString(), rows.contains("test_task_child2|xxx.child2_t|dwh_test|taskhost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child2|(row1.target)|dwh_test|taskhost|write"));
		List<String> chain = chainRows(a);
		assertEquals(chain.toString(), 3, chain.size());
		assertTrue(chain.contains("test_task_parent->test_task_child1"));
		assertTrue(chain.contains("test_task_parent->test_task_child2"));
		assertTrue(chain.contains("test_task_child1->test_task_parent"));
	}

	@Test
	public void testTaskWithoutValues() throws Exception {
		// the flow of the context component has no rows: the child jobs get the parent's own context
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("test_task_parent");
		Map<String, Object> values = new HashMap<>();
		a.setContextValues(values);
		a.analyse();
		List<String> rows = tableRows(a);
		assertEquals(3, a.getCountJobs());
		assertTrue(rows.toString(), rows.contains("test_task_child1|public.child1_t|child1db|parenthost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child2|xxx.child2_t|dwh_test|parenthost|read"));
	}

	@Test
	public void testJobNameWithoutContextValues() throws Exception {
		// without context values the child jobs are not followed (as before)
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("test_task_parent");
		a.analyse();
		assertEquals(1, a.getCountJobs());
		assertEquals(tableRows(a).toString(), 1, a.getTables().size());
		assertEquals(2, a.getJobChain().size());
	}

	@Test
	public void testChildJobAsTask() throws Exception {
		// a child job as task: its own child (the parent) with the whole context, the parent's children again
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("test_task_child1");
		a.setContextValue("pg_host", "taskhost");
		a.analyse();
		List<String> rows = tableRows(a);
		assertEquals(3, a.getCountJobs());
		assertTrue(rows.toString(), rows.contains("test_task_child1|public.child1_t|child1db|taskhost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_parent|public.parent_t|parentdb|taskhost|read"));
		assertTrue(rows.toString(), rows.contains("test_task_child2|xxx.child2_t|dwh_test|taskhost|read"));
	}

	@Test
	public void testEvaluateExpression() {
		List<ContextParameter> context = new ArrayList<>();
		ContextParameter p = new ContextParameter("env");
		p.setValue("test");
		context.add(p);
		assertEquals("test", AnalyseProject.evaluateExpression("context.env", context, "job1"));
		assertEquals("dwh_test_1", AnalyseProject.evaluateExpression("\"dwh_\" + context.env + \"_\" + 1", context, "job1"));
		assertEquals("a+b \"c\"", AnalyseProject.evaluateExpression("\"a+b \\\"c\\\"\"", context, "job1"));
		assertEquals("job1_x", AnalyseProject.evaluateExpression("jobName + \"_x\"", context, "job1"));
		// computed at runtime
		assertEquals(null, AnalyseProject.evaluateExpression("context.unknown", context, "job1"));
		assertEquals(null, AnalyseProject.evaluateExpression("row1.name", context, "job1"));
		assertEquals(null, AnalyseProject.evaluateExpression("((String)globalMap.get(\"x\"))", context, "job1"));
		assertEquals(null, AnalyseProject.evaluateExpression("\"t_\" + row1.id", context, "job1"));
		assertEquals(null, AnalyseProject.evaluateExpression("TalendDate.getDate(\"yyyy\")", context, "job1"));
		// as written: a flow column in brackets, so that it is not taken as qualified name
		assertEquals("(row1.name)", AnalyseProject.asWritten("row1.name"));
		assertEquals("((String)globalMap.get(\"x\"))", AnalyseProject.asWritten(" ((String)globalMap.get(\"x\")) "));
	}

}
