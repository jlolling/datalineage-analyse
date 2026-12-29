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
			rows.add(t.getJobName() + "|" + t.getQualifiedTableName() + "|" + t.getDatabase() + "|" + t.getLocation() + "|" + t.getIoType());
		}
		return rows;
	}

	private static String analyseError(AnalyseProject a) {
		try {
			a.analyse();
		} catch (Exception e) {
			return e.getMessage();
		}
		return null;
	}

	@Test
	public void testFilterMatchesNoJob() throws Exception {
		// job name and pattern must both match: here they exclude each other
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("L_S_120_LOAD_SAP_CH_CustInvoice");
		a.setJobNamePattern("^ai_smar_");
		String message = analyseError(a);
		assertTrue(message, message != null && message.contains("job name: L_S_120_LOAD_SAP_CH_CustInvoice and job name pattern: ^ai_smar_ (a job must match both)"));
		// also with die on error false: the settings are wrong, not a job
		a = new AnalyseProject(projectRoot);
		a.setDieOnError(false);
		a.setJobName("no_such_job");
		message = analyseError(a);
		assertTrue(message, message != null && message.startsWith("No job of the project") && message.endsWith("job name: no_such_job"));
		a = new AnalyseProject(projectRoot);
		a.setJobNamePattern("^no_such_");
		message = analyseError(a);
		assertTrue(message, message != null && message.endsWith("job name pattern: ^no_such_"));
		// a matching filter works as before
		a = new AnalyseProject(projectRoot);
		a.setJobName("L_S_120_LOAD_SAP_CH_CustInvoice");
		a.setJobNamePattern("^L_S_");
		a.analyse();
		assertEquals(1, a.getCountJobs());
	}

	@Test
	public void testTableNamesWithJobNameAndConnectionDatabase() throws Exception {
		// MySQL tables named with jobName, database from DBNAME of the referenced connection (context variable)
		String job = "L_S_120_LOAD_SAP_CH_CustInvoice";
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName(job);
		a.analyse();
		assertEquals(1, a.getCountJobs());
		assertTrue(a.getErrors().isEmpty());
		List<String> split = new ArrayList<>();
		for (AnalyseProject.TableUsage t : a.getTables()) {
			split.add(t.getDatabase() + "|" + t.getSchema() + "|" + t.getTableName() + "|" + t.getLocation() + "|" + t.getIoType());
		}
		String prefix = job.toLowerCase() + "_";
		String[] written = {"lookupordertype", "customer_tmp", "customer", "customer_all", "invoicevbrk",
				"invoicevbrp", "invoicevbak", "invoicevbap", "invoicelikp", "invoicevbfa"};
		for (String t : written) {
			assertTrue(t + ": " + split, split.contains("dkg_data|null|" + prefix + t + "|192.168.1.13|write"));
			assertTrue(t + ": " + split, split.contains("dkg_data|null|" + prefix + t + "|192.168.1.13|create"));
		}
		String[] read = {"customer_tmp", "customer", "customer_all", "invoicevbrk"};
		for (String t : read) {
			assertTrue(t + ": " + split, split.contains("dkg_data|null|" + prefix + t + "|192.168.1.13|read"));
		}
		assertTrue(split.contains("dkg_data|null|" + prefix + "customer_tmp|192.168.1.13|drop"));
		assertTrue(split.contains("dwh|null|dim_date|192.168.1.13|read"));
		// SAP tables: the system id of the tSAPRFCConnection (SYSTEMID, here context.SAP_XZ4_SystemNumber) as database, no schema
		assertTrue(split.toString(), split.contains("00|null|vbrk|192.168.4.4|read"));
		assertTrue(split.toString(), split.contains("00|null|/kloe/ave929_2|192.168.4.4|read"));
		// every table of the MySQL connection has its database
		for (String row : split) {
			if (row.contains("|192.168.1.13|")) {
				assertFalse(row, row.startsWith("null|"));
			}
		}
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
		assertEquals(15, a.getCountJobs());
		assertTrue(a.getErrors().isEmpty());
		// Oracle: no database, the instance is in SCHEMA; LOCATION is only the host
		assertTrue(rows.contains("test_oracle_tables|scott.emp|null|orahost1|read"));
		assertTrue(rows.contains("test_oracle_tables|dwh_core.fact_sales|null|orarac|write"));
		// Oracle with only a TNS alias (OCI): the alias is the location
		assertTrue(rows.toString(), rows.contains("test_oracle_tables|import.t_raw|null|tns_stage|read"));
		assertTrue(rows.contains("test_db_types|stage.t1|null|10.0.0.11..13|write"));
		assertTrue(rows.contains("test_db_types|t_vertica|null|null|create"));
		assertTrue(rows.contains("test_db_types|core.t_sf|dwh|xy12345.eu-central-1|create"));
		assertTrue(rows.contains("test_db_types|dbo.ta_ms|sales|sqlhost|drop"));
		assertTrue(rows.contains("test_bulk_tables|stage9.bulk_exa|null|exa9|drop"));
		// schema and table name as separate fields
		List<String> split = new ArrayList<>();
		for (AnalyseProject.TableUsage t : a.getTables()) {
			split.add(t.getJobName() + "|" + t.getDatabase() + "|" + t.getSchema() + "|" + t.getTableName() + "|" + t.getIoType());
		}
		// Oracle: the instance as schema, the Oracle schema is left out
		assertTrue(split.contains("test_oracle_tables|null|orcl|emp|read"));
		assertTrue(split.contains("test_oracle_tables|null|dwh|fact_sales|write"));
		// OCI: only the TNS alias is known
		assertTrue(split.toString(), split.contains("test_oracle_tables|null|tns_stage|t_raw|read"));
		// other databases keep database and schema
		assertTrue(split.contains("test_db_types|dwh|core|fact|write"));
		assertTrue(split.contains("test_db_types|null|null|t_vertica|create"));
		// MySQL: no schema, the database is in DATABASE
		assertTrue(split.contains("test_db_types|shop|null|orders|read"));
		// a name computed at runtime is not split
		assertTrue(split.toString(), split.contains("test_db_types|dwh|null|((string)globalmap.get(row1.name))|write"));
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

	@Test
	public void testJobNameAndContextValues() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("TEST_ORACLE_TABLES"); // exact name, case ignored
		a.setContextValue("ora_host", "otherhost");
		a.setContextValue("ora_user", ""); // empty: the value of the job is kept
		a.setContextValue("not_in_job", "x");
		a.analyse();
		assertEquals(1, a.getCountJobs());
		List<String> rows = tableRows(a);
		assertTrue(rows.toString(), rows.contains("test_oracle_tables|scott.emp|null|otherhost|read"));
		assertFalse(rows.contains("test_oracle_tables|scott.emp|null|orahost1|read"));
		// the cached project is shared: the next analysis without values gets the context of the job
		AnalyseProject b = new AnalyseProject(projectRoot);
		b.setJobName("test_oracle_tables");
		b.analyse();
		assertTrue(tableRows(b).contains("test_oracle_tables|scott.emp|null|orahost1|read"));
	}

	@Test
	public void testContextValuesNotInAllJobs() throws Exception {
		// the values (e.g. of a task) define more variables than most jobs have: no error, other jobs unchanged
		AnalyseProject plain = new AnalyseProject(projectRoot);
		plain.analyse();
		List<String> rowsPlain = tableRows(plain);
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setContextValue("ora_host", "otherhost");
		for (int i = 0; i < 50; i++) {
			a.setContextValue("var_of_another_job_" + i, "value" + i);
		}
		a.analyse();
		assertEquals(plain.getCountJobs(), a.getCountJobs());
		List<String> rows = tableRows(a);
		assertEquals(rowsPlain.size(), rows.size());
		assertTrue(rows.toString(), rows.contains("test_oracle_tables|scott.emp|null|otherhost|read"));
		for (String r : rowsPlain) {
			if (r.contains("orahost1") == false) {
				assertTrue(r, rows.contains(r));
			}
		}
	}

	@Test
	public void testJobNameIsExact() throws Exception {
		AnalyseProject a = new AnalyseProject(projectRoot);
		a.setJobName("test_child_job1"); // the pattern would also find test_child_job11
		a.analyse();
		assertEquals(1, a.getCountJobs());
		AnalyseProject b = new AnalyseProject(projectRoot);
		b.setJobName("test_child_job1");
		b.setJobNamePattern("^test_job_chain$"); // both must match: no job, an error
		String message = analyseError(b);
		assertTrue(message, message != null && message.contains("(a job must match both)"));
		assertEquals(0, b.getCountJobs());
	}

	@Test
	public void testProjectReadOnce() throws Exception {
		Project p1 = Project.getProject(projectRoot);
		Project p2 = Project.getProject(projectRoot + "/../TEST/");
		assertTrue("the same canonical folder gives the cached project", p1 == p2);
		Project.removeProject(projectRoot);
		assertFalse(p1 == Project.getProject(projectRoot));
	}

	@Test
	public void testParallelAnalyses() throws Exception {
		List<Thread> threads = new ArrayList<>();
		List<Throwable> errors = java.util.Collections.synchronizedList(new ArrayList<>());
		List<String> hosts = java.util.Collections.synchronizedList(new ArrayList<>());
		for (int i = 0; i < 8; i++) {
			final String host = "host" + i;
			Thread t = new Thread(() -> {
				try {
					AnalyseProject a = new AnalyseProject(projectRoot);
					a.setDefaultContext("production,Default");
					a.setContextValue("ora_host", host);
					a.analyse();
					for (String r : tableRows(a)) {
						if (r.startsWith("test_oracle_tables|scott.emp|")) {
							hosts.add(r);
						}
					}
				} catch (Throwable e) {
					errors.add(e);
				}
			});
			threads.add(t);
			t.start();
		}
		for (Thread t : threads) {
			t.join();
		}
		assertTrue(errors.toString(), errors.isEmpty());
		for (int i = 0; i < 8; i++) {
			assertTrue(hosts.toString(), hosts.contains("test_oracle_tables|scott.emp|null|host" + i + "|read"));
		}
	}

	@Test(expected = Exception.class)
	public void testEmptyProjectFails() throws Exception {
		new AnalyseProject(TestUtil.getWorkDir() + "src/test/java").analyse();
	}

}
