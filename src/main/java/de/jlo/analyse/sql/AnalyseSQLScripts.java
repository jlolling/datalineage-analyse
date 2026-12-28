package de.jlo.analyse.sql;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Analyses SQL scripts: one file, or all files of a folder matching a file name pattern.
 * Used by the component tAnalyseSQLScript: after analyse() the method next() runs through the tables,
 * one entry per script, table and kind of use (read, write, create, drop).
 */
public class AnalyseSQLScripts {

	private static final Logger LOG = LogManager.getLogger(AnalyseSQLScripts.class);
	public static final String IO_TYPE_READ = "read";
	public static final String IO_TYPE_WRITE = "write";
	public static final String IO_TYPE_CREATE = "create";
	public static final String IO_TYPE_DROP = "drop";

	private final String path;
	private String filePattern = "*.sql";
	private boolean includeSubFolders = false;
	private String encoding = "UTF-8";
	private String defaultDatabase = null;
	private String defaultSchema = null;
	private boolean schemaIsDatabase = false;
	private boolean dieOnError = true;
	private final List<ScriptTable> tables = new ArrayList<>();
	private final List<String> errors = new ArrayList<>();
	private final List<String> parserErrors = new ArrayList<>();
	private int countScripts = 0;
	private int index = -1;

	/**
	 * A table used by a script.
	 */
	public static class ScriptTable {

		private final String script;
		private final SQLTable table;
		private final String ioType;

		public ScriptTable(String script, SQLTable table, String ioType) {
			this.script = script;
			this.table = table;
			this.ioType = ioType;
		}

		/** @return the path of the script */
		public String getScript() {
			return script;
		}

		/** @return the database in lower case, null if not known */
		public String getDatabase() {
			return lower(table.getDatabaseName());
		}

		/** @return the schema in lower case, null if not known */
		public String getSchema() {
			return lower(table.getSchemaName());
		}

		/** @return the table name without database and schema in lower case */
		public String getTableName() {
			return lower(table.getTableName());
		}

		/** @return read, write, create or drop */
		public String getIoType() {
			return ioType;
		}

		public SQLTable getTable() {
			return table;
		}

		@Override
		public String toString() {
			return script + ": " + table.getAbsoluteName() + " " + ioType;
		}

	}

	/**
	 * @param path a SQL script or a folder with SQL scripts
	 */
	public AnalyseSQLScripts(String path) {
		if (path == null || path.trim().isEmpty()) {
			throw new IllegalArgumentException("path cannot be null or empty");
		}
		this.path = path.trim();
	}

	private static String lower(String s) {
		return s == null ? null : s.toLowerCase(Locale.ROOT);
	}

	private static String emptyToNull(String s) {
		if (s == null || s.trim().isEmpty()) {
			return null;
		}
		return s.trim();
	}

	/**
	 * @param filePattern glob pattern for the file names in a folder (e.g. *.sql, case ignored), empty for *.sql
	 */
	public void setFilePattern(String filePattern) {
		filePattern = emptyToNull(filePattern);
		this.filePattern = filePattern != null ? filePattern : "*.sql";
	}

	/**
	 * @param includeSubFolders true: the scripts of the sub folders are analysed too
	 */
	public void setIncludeSubFolders(boolean includeSubFolders) {
		this.includeSubFolders = includeSubFolders;
	}

	/**
	 * @param encoding encoding of the scripts, empty for UTF-8
	 */
	public void setEncoding(String encoding) {
		encoding = emptyToNull(encoding);
		this.encoding = encoding != null ? encoding : "UTF-8";
	}

	/**
	 * @param defaultDatabase the database of the tables written without database, can be empty
	 */
	public void setDefaultDatabase(String defaultDatabase) {
		this.defaultDatabase = emptyToNull(defaultDatabase);
	}

	/**
	 * @param defaultSchema the schema of the tables written without schema, can be empty
	 */
	public void setDefaultSchema(String defaultSchema) {
		this.defaultSchema = emptyToNull(defaultSchema);
	}

	/**
	 * @param schemaIsDatabase true for MySQL, MariaDB: in database.table the first part is the database
	 */
	public void setSchemaIsDatabase(boolean schemaIsDatabase) {
		this.schemaIsDatabase = schemaIsDatabase;
	}

	/**
	 * @param dieOnError true: a script that cannot be read stops the analysis, false: it is skipped and the error is collected
	 */
	public void setDieOnError(boolean dieOnError) {
		this.dieOnError = dieOnError;
	}

	/**
	 * @return the scripts to analyse: the file, or the matching files of the folder sorted by path
	 */
	public List<File> getScripts() throws IOException {
		File f = new File(path);
		if (f.isFile()) {
			List<File> list = new ArrayList<>();
			list.add(f);
			return list;
		}
		if (f.isDirectory() == false) {
			throw new IOException("The SQL script or folder: " + path + " does not exist.");
		}
		PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + filePattern.toLowerCase(Locale.ROOT));
		try (Stream<Path> stream = includeSubFolders ? Files.walk(f.toPath()) : Files.list(f.toPath())) {
			return stream
					.filter(Files::isRegularFile)
					.filter(p -> matcher.matches(Path.of(p.getFileName().toString().toLowerCase(Locale.ROOT))))
					.sorted()
					.map(Path::toFile)
					.collect(Collectors.toList());
		}
	}

	/**
	 * Analyses all scripts.
	 */
	public void analyse() throws Exception {
		for (File script : getScripts()) {
			countScripts++;
			try {
				analyseScript(script);
			} catch (Exception e) {
				String message = "Analyse script: " + script.getPath() + " failed: " + e.getMessage();
				if (dieOnError) {
					throw new Exception(message, e);
				}
				LOG.warn(message, e);
				errors.add(message);
			}
		}
		index = -1;
	}

	private void analyseScript(File script) throws Exception {
		String code = new String(Files.readAllBytes(script.toPath()), encoding);
		StrictSQLParser parser = new StrictSQLParser();
		parser.setDefaultSchema(defaultSchema);
		parser.setDefaultDatabase(defaultDatabase);
		parser.setSchemaIsDatabase(schemaIsDatabase);
		if (code.trim().isEmpty() == false) {
			parser.parseScriptFromCode(code);
		}
		if (parser.getParserErrorLog() != null) {
			// the statements were analysed by the fallback
			parserErrors.add(script.getPath() + ": " + parser.getParserErrorLog());
		}
		String name = script.getPath();
		for (SQLTable t : parser.getTablesRead()) {
			tables.add(new ScriptTable(name, t, IO_TYPE_READ));
		}
		for (SQLTable t : parser.getTablesWritten()) {
			tables.add(new ScriptTable(name, t, IO_TYPE_WRITE));
		}
		for (SQLTable t : parser.getTablesCreated()) {
			tables.add(new ScriptTable(name, t, IO_TYPE_CREATE));
		}
		for (SQLTable t : parser.getTablesDropped()) {
			tables.add(new ScriptTable(name, t, IO_TYPE_DROP));
		}
	}

	/**
	 * Moves to the next table.
	 * @return true if there is a table at this position
	 */
	public boolean next() {
		index++;
		return index < tables.size();
	}

	public ScriptTable getCurrentTable() {
		return tables.get(index);
	}

	public List<ScriptTable> getTables() {
		return tables;
	}

	/**
	 * @return number of scripts found (also those failing)
	 */
	public int getCountScripts() {
		return countScripts;
	}

	/**
	 * @return the errors of scripts that could not be analysed (only with die on error false)
	 */
	public List<String> getErrors() {
		return errors;
	}

	/**
	 * @return the errors as one text, null if there is none
	 */
	public String getErrorMessage() {
		return errors.isEmpty() ? null : String.join("\n", errors);
	}

	/**
	 * @return per script the statements the strict parser could not parse (analysed by regular expressions)
	 */
	public List<String> getParserErrors() {
		return parserErrors;
	}

}
