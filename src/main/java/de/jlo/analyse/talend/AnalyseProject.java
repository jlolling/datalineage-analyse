package de.jlo.analyse.talend;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.jlo.analyse.DatabaseTable;

/**
 * Analyses all jobs (latest version) of a Talend or Talaxie project:
 * the tables each job reads, writes and creates, and the jobs each job calls with tRunJob.
 * Used by the component tAnalyseTalendJobs: after analyse() the method next() runs through both results,
 * the current entries are available as long as there are any (hasCurrentTable, hasCurrentJobChain).
 */
public class AnalyseProject {

	private static final Logger LOG = LogManager.getLogger(AnalyseProject.class);
	public static final String IO_TYPE_READ = "read";
	public static final String IO_TYPE_WRITE = "write";
	public static final String IO_TYPE_CREATE = "create";
	public static final String IO_TYPE_DROP = "drop";

	private final String projectRootDir;
	private String defaultContext = null;
	private String jobNamePattern = null;
	private boolean dieOnError = true;
	private final List<TableUsage> tables = new ArrayList<>();
	private final List<JobCall> jobChain = new ArrayList<>();
	private final List<String> errors = new ArrayList<>();
	private int countJobs = 0;
	private int index = -1;

	/**
	 * A table used by a job.
	 */
	public static class TableUsage {

		private final String jobName;
		private final DatabaseTable table;
		private final String ioType;

		private final String database;
		private final String schema;
		private final String tableName;

		public TableUsage(String jobName, DatabaseTable table, String ioType) {
			this.jobName = jobName;
			this.table = table;
			this.ioType = ioType;
			String name = table.getTableName();
			int lastDot = name.lastIndexOf('.');
			String tableSchema = null;
			if (AnalyseTables.isJavaExpression(name) || lastDot <= 0 || lastDot == name.length() - 1) {
				// a name computed at runtime is not split
				this.tableName = name;
			} else {
				tableSchema = name.substring(0, lastDot);
				this.tableName = name.substring(lastDot + 1);
			}
			if (table.isOracle()) {
				// Oracle: the instance (SID, service name, TNS alias) is delivered as schema, the Oracle schema is left out
				this.database = null;
				this.schema = table.getDatabaseName();
			} else {
				this.database = table.getDatabaseName();
				this.schema = tableSchema;
			}
		}

		public String getJobName() {
			return jobName;
		}

		/**
		 * @return the table name without schema (a name computed at runtime as written)
		 */
		public String getTableName() {
			return tableName;
		}

		/**
		 * @return the schema, null if not known (MySQL/MariaDB: always null, the database is in getDatabase();
		 * Oracle: the instance, SID, service name or TNS alias)
		 */
		public String getSchema() {
			return schema;
		}

		/**
		 * @return schema.table, the schema only if known
		 */
		public String getQualifiedTableName() {
			return table.getTableName();
		}

		/**
		 * @return the database, null if not known (always null for Oracle, the instance is the schema)
		 */
		public String getDatabase() {
			return database;
		}

		/**
		 * @return host/database, the parts only if known, null if both are unknown
		 */
		public String getLocation() {
			String host = table.getDatabaseHost();
			String database = table.getDatabaseName();
			if (host == null && database == null) {
				return null;
			}
			return (host != null ? host : "") + (database != null ? "/" + database : "");
		}

		/**
		 * @return read, write, create or drop
		 */
		public String getIoType() {
			return ioType;
		}

		@Override
		public String toString() {
			return jobName + " " + ioType + " " + table;
		}

	}

	/**
	 * A job calling another job with tRunJob.
	 */
	public static class JobCall {

		private final String parentJob;
		private final String childJob;

		public JobCall(String parentJob, String childJob) {
			this.parentJob = parentJob;
			this.childJob = childJob;
		}

		public String getParentJob() {
			return parentJob;
		}

		public String getChildJob() {
			return childJob;
		}

		@Override
		public String toString() {
			return parentJob + " -> " + childJob;
		}

	}

	/**
	 * @param projectRootDir the project folder (containing talend.project)
	 */
	public AnalyseProject(String projectRootDir) {
		if (projectRootDir == null || projectRootDir.trim().isEmpty()) {
			throw new IllegalArgumentException("projectRootDir cannot be null or empty");
		}
		this.projectRootDir = projectRootDir.trim();
	}

	/**
	 * @param defaultContext the context names to take the context values from, comma separated, the first existing one is used
	 */
	public void setDefaultContext(String defaultContext) {
		if (defaultContext != null && defaultContext.trim().isEmpty() == false) {
			this.defaultContext = defaultContext.trim();
		} else {
			this.defaultContext = null;
		}
	}

	/**
	 * @param jobNamePattern regular expression, only jobs whose name contains a match are analysed (case ignored)
	 */
	public void setJobNamePattern(String jobNamePattern) {
		if (jobNamePattern != null && jobNamePattern.trim().isEmpty() == false) {
			this.jobNamePattern = jobNamePattern.trim();
		} else {
			this.jobNamePattern = null;
		}
	}

	/**
	 * @param dieOnError true: an error in a job stops the analysis, false: the job is skipped and the error is collected
	 */
	public void setDieOnError(boolean dieOnError) {
		this.dieOnError = dieOnError;
	}

	/**
	 * Reads the project and analyses all jobs in their latest version.
	 */
	public void analyse() throws Exception {
		Project project = new Project();
		project.setDefaultContext(defaultContext);
		project.readProject(projectRootDir);
		if (project.getCountJobs() == 0) {
			throw new Exception("The project does not contain jobs. Check the project root folder: " + projectRootDir);
		}
		for (Job job : project.getJobs(jobNamePattern, true)) {
			countJobs++;
			try {
				analyseJob(job);
			} catch (Exception e) {
				String message = "Analyse job: " + job.getJobName() + " failed: " + e.getMessage();
				if (dieOnError) {
					throw new Exception(message, e);
				}
				LOG.warn(message, e);
				errors.add(message);
			}
		}
		index = -1;
	}

	private void analyseJob(Job job) throws Exception {
		String jobName = job.getJobName();
		AnalyseTables analyseTables = new AnalyseTables(job);
		analyseTables.analyseTables();
		List<TableUsage> jobTables = new ArrayList<>();
		for (DatabaseTable t : analyseTables.getListInputTables()) {
			jobTables.add(new TableUsage(jobName, t, IO_TYPE_READ));
		}
		for (DatabaseTable t : analyseTables.getListOutputTables()) {
			jobTables.add(new TableUsage(jobName, t, IO_TYPE_WRITE));
		}
		for (DatabaseTable t : analyseTables.getListCreateTables()) {
			jobTables.add(new TableUsage(jobName, t, IO_TYPE_CREATE));
		}
		for (DatabaseTable t : analyseTables.getListDropTables()) {
			jobTables.add(new TableUsage(jobName, t, IO_TYPE_DROP));
		}
		AnalyseEmbeddedJobs analyseEmbeddedJobs = new AnalyseEmbeddedJobs(job);
		analyseEmbeddedJobs.analyse();
		List<JobCall> calls = new ArrayList<>();
		for (String child : analyseEmbeddedJobs.getEmbeddedJobNames()) {
			if (child != null && child.trim().isEmpty() == false) {
				calls.add(new JobCall(jobName, child));
			}
		}
		// add the results only if the whole job was analysed
		tables.addAll(jobTables);
		jobChain.addAll(calls);
	}

	/**
	 * Moves to the next entry of both results.
	 * @return true as long as one of the results has an entry at this position
	 */
	public boolean next() {
		index++;
		return index < tables.size() || index < jobChain.size();
	}

	public boolean hasCurrentTable() {
		return index >= 0 && index < tables.size();
	}

	public TableUsage getCurrentTable() {
		return tables.get(index);
	}

	public boolean hasCurrentJobChain() {
		return index >= 0 && index < jobChain.size();
	}

	public JobCall getCurrentJobChain() {
		return jobChain.get(index);
	}

	public List<TableUsage> getTables() {
		return tables;
	}

	public List<JobCall> getJobChain() {
		return jobChain;
	}

	public int getCountJobs() {
		return countJobs;
	}

	/**
	 * @return the errors of jobs that could not be analysed (only with dieOnError false)
	 */
	public List<String> getErrors() {
		return errors;
	}

	/**
	 * @return the error messages separated by line breaks or null if there are none
	 */
	public String getErrorMessage() {
		if (errors.isEmpty()) {
			return null;
		}
		return String.join("\n", errors);
	}

}
