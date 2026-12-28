package de.jlo.analyse.talend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import de.jlo.analyse.TestUtil;

public class TestAnalyseProject {

	private String projectRoot = TestUtil.getWorkDir() + "src/test/resources/TEST";

	private static List<String> tableRows(AnalyseProject a) {
		List<String> rows = new ArrayList<>();
		for (AnalyseProject.TableUsage t : a.getTables()) {
			rows.add(t.getJobName() + "|" + t.getTableName() + "|" + t.getDatabase() + "|" + t.getLocation() + "|" + t.getIoType());
		}
		return rows;
	}

	@Test
	public void testAnalyseProject() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setDefaultContext("production,Default");
		a.setDieOnError(false);
		a.analyse();
		List<String> rows = tableRows(a);
		rows.forEach(System.out::println);
		a.getJobChain().forEach(System.out::println);
		System.out.println("Errors: " + a.getErrors());
		assertEquals(14, a.getCountJobs());
		assertTrue(a.getErrors().isEmpty());
		assertTrue(rows.contains("test_oracle_tables|scott.emp|orcl|orahost1/orcl|read"));
		assertTrue(rows.contains("test_oracle_tables|dwh_core.fact_sales|dwh|orarac/dwh|write"));
		assertTrue(rows.contains("test_db_types|stage.t1|null|10.0.0.11..13|write"));
		assertTrue(rows.contains("test_db_types|t_vertica|null|null|create"));
		assertTrue(rows.contains("test_db_types|core.t_sf|dwh|xy12345.eu-central-1/dwh|create"));
		assertTrue(rows.contains("test_db_types|dbo.ta_ms|sales|sqlhost/sales|drop"));
		assertTrue(rows.contains("test_bulk_tables|stage9.bulk_exa|null|exa9|drop"));
		boolean found = false;
		for (AnalyseProject.JobCall c : a.getJobChain()) {
			if (c.getParentJob().equals("test_job_chain") && c.getChildJob().equals("test_child_job1")) {
				found = true;
			}
		}
		assertTrue("job chain test_job_chain -> test_child_job1 missing", found);
	}

	@Test
	public void testNextDeliversBothResults() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobNamePattern("test_job_chain|test_child_job1");
		a.analyse();
		int countTables = 0;
		int countChain = 0;
		int loops = 0;
		while (a.next()) {
			loops++;
			if (a.hasCurrentTable()) {
				countTables++;
			}
			if (a.hasCurrentJobChain()) {
				countChain++;
			}
		}
		assertEquals(a.getTables().size(), countTables);
		assertEquals(a.getJobChain().size(), countChain);
		assertEquals(Math.max(countTables, countChain), loops);
		assertFalse(a.hasCurrentTable());
		// the pattern is searched in the name: test_child_job1 also finds test_child_job11
		assertEquals(3, a.getCountJobs());
	}

	@Test(expected = Exception.class)
	public void testEmptyProjectFails() throws Exception {
		new AnalyseProject(TestUtil.getWorkDir() + "src/test/java").analyse();
	}

}
