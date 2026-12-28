package de.jlo.analyse.sql;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.Executors;

import net.sf.jsqlparser.parser.CCJSqlParser;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.StringProvider;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.create.table.CreateTable;
import net.sf.jsqlparser.statement.create.view.CreateView;
import net.sf.jsqlparser.statement.alter.Alter;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterOperation;
import net.sf.jsqlparser.statement.alter.RenameTableStatement;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.drop.Drop;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.merge.Merge;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.truncate.Truncate;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.upsert.Upsert;

public class StrictSQLParser {
	
	private static final Pattern DROP_TABLE_PATTERN = Pattern.compile("^drop\\s+table\\s+(?:if\\s+exists\\s+)?([^\\s;(]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern ALTER_RENAME_PATTERN = Pattern.compile("^alter\\s+table\\s+(?:if\\s+exists\\s+)?([^\\s;(]+)\\s+rename\\s+to\\s+([^\\s;(]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern SP_RENAME_PATTERN = Pattern.compile("^(?:exec(?:ute)?\\s+)?(?:\\[?\\w+\\]?\\.)*\\[?sp_rename\\]?\\s+(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern SELECT_INTO_PATTERN = Pattern.compile("^(?:with\\b.*?)?select\\b.*?\\binto\\s+(?:(temp|temporary|unlogged)\\s+)?(?:table\\s+)?([^\\s,;()]+)\\s+from\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern CREATE_TABLE_LIKE_PATTERN = Pattern.compile("^create\\s+(?:or\\s+replace\\s+)?(?:(?:global\\s+|local\\s+)?(temp|temporary)\\s+)?table\\s+(?:if\\s+not\\s+exists\\s+)?([^\\s(]+)\\s*\\(?\\s*like\\s+([^\\s,;)]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern CTAS_DATA_CLAUSE = Pattern.compile("\\s+(with\\s+(no\\s+)?data|definition\\s+only)\\s*;?\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern CTAS_PATTERN = Pattern.compile("^create\\s+.*?\\btable\\s+.*?\\bas\\s*\\(?\\s*(?:select|with)\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern INSERT_DIRECTORY_PATTERN = Pattern.compile("\\binsert\\s+overwrite\\s+(?:local\\s+)?directory\\s+'[^']*'.*?(?=\\bselect\\b)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern INSERT_OVERWRITE_PATTERN = Pattern.compile("\\binsert\\s+(?:overwrite\\s+(?:into\\s+)?(?:table\\s+)?|into\\s+table\\s+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern INSERT_PARTITION_PATTERN = Pattern.compile("(\\binsert\\s+into\\s+[^\\s(]+)\\s+partition\\s*\\([^)]*\\)(?:\\s+if\\s+not\\s+exists)?", Pattern.CASE_INSENSITIVE);
	private static final Pattern MULTI_INSERT_PATTERN = Pattern.compile("^from\\s+(.+?)\\s+insert\\s+(?:overwrite|into)\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern MULTI_INSERT_TARGET_PATTERN = Pattern.compile("\\binsert\\s+(?:overwrite\\s+(?:into\\s+)?|into\\s+)(?:table\\s+)?([^\\s(]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern ON_CONFLICT_PATTERN = Pattern.compile("\\bon\\s+conflict\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MERGE_UPDATE_ALL_BY_NAME = Pattern.compile("\\bupdate\\s+all\\s+by\\s+name\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MERGE_INSERT_ALL_BY_NAME = Pattern.compile("\\binsert\\s+all\\s+by\\s+name\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MERGE_USING_TABLE = Pattern.compile("\\busing\\s+([^\\s(;]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern SNOWFLAKE_STAGE = Pattern.compile("(?i)\\b(from|join|using)(\\s+)@[^\\s,;()]+");
	private static final Pattern SNOWFLAKE_STAGE_OPTIONS = Pattern.compile("(?i)(\\b(?:from|join|using)\\s+dual)\\s*\\(\\s*(?:file_format|pattern)\\s*=>[^)]*\\)");
	private static final Pattern SNOWFLAKE_JSON_PATH = Pattern.compile("(?<=[\\w)\\]\"])(?<!:):(?![:=])(?:\"[^\"]*\"|[A-Za-z_]\\w*)(?:\\.(?:\"[^\"]*\"|[A-Za-z_]\\w*)|\\[\\d+\\])*");
	private static final Pattern SNOWFLAKE_QUALIFIED_POSITION = Pattern.compile("\\.\\$(\\d+)");
	private static final Pattern COPY_INTO_PATTERN = Pattern.compile("^copy\\s+into\\s+('[^']*'|@[^\\s(]+|[^\\s(]+)\\s*(?:\\([^)]*\\))?\\s*from\\s+", Pattern.CASE_INSENSITIVE);
	private static final Pattern COPY_VALIDATION_MODE = Pattern.compile("\\bvalidation_mode\\s*=", Pattern.CASE_INSENSITIVE);
	private static final Pattern UNLOAD_PATTERN = Pattern.compile("^unload\\s*\\(\\s*'", Pattern.CASE_INSENSITIVE);
	private static final Pattern COPY_TABLE_PATTERN = Pattern.compile("^copy\\s+(?!into\\b)([^\\s(]+)\\s*(?:\\([^)]*\\))?\\s*(from|to)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern COPY_QUERY_PATTERN = Pattern.compile("^copy\\s*\\(", Pattern.CASE_INSENSITIVE);
	private static final Pattern COPY_NOLOAD = Pattern.compile("\\bnoload\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern INSERT_ALL_PATTERN = Pattern.compile("^insert\\s+(?:all|first)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern INSERT_ALL_TARGET = Pattern.compile("\\binto\\s+([^\\s(]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_MERGE_START = Pattern.compile("^(?:with\\b.*?\\)\\s*)?merge\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern MSSQL_MERGE_TOP = Pattern.compile("\\bmerge\\s+top\\s*\\([^)]*\\)(?:\\s+percent)?", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_MERGE_WITHOUT_INTO = Pattern.compile("\\bmerge\\s+(?!(?:/\\*.*?\\*/\\s*)?into\\b)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_TABLE_HINT = Pattern.compile("\\bwith\\s*\\(\\s*(?:holdlock|serializable|tablock|tablockx|updlock|rowlock|paglock|nolock|readpast|readcommitted|repeatableread|xlock|index)\\b[^)]*\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_NOT_MATCHED_BY_TARGET = Pattern.compile("\\bnot\\s+matched\\s+by\\s+target\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_NOT_MATCHED_BY_SOURCE = Pattern.compile("\\bnot\\s+matched\\s+by\\s+source\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_DEFAULT_VALUES = Pattern.compile("\\binsert\\s+default\\s+values\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern MSSQL_OUTPUT = Pattern.compile("(?<![.\\w\\[\\]\"])output\\s+(?![=,)])(.*)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern MSSQL_OUTPUT_INTO = Pattern.compile("\\binto\\s+([^\\s(;]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern DB2_MERGE_ELSE_IGNORE = Pattern.compile("\\belse\\s+ignore\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern DB2_MERGE_SIGNAL = Pattern.compile("(\\bthen\\s+)signal\\s+sqlstate\\s+(?:value\\s+)?'[^']*'(?:\\s+set\\s+message_text\\s*=\\s*(?:'(?:[^']|'')*'|[^\\s;]+))?", Pattern.CASE_INSENSITIVE);
	private static final Pattern DB2_MERGE_USING_TABLE = Pattern.compile("\\busing\\s+table\\s*\\(", Pattern.CASE_INSENSITIVE);
	private static final Pattern PG_MERGE_NOT_MATCHED_DO_NOTHING = Pattern.compile("(\\bnot\\s+matched\\b(?:(?!\\bwhen\\b).)*?\\bthen\\s+)do\\s+nothing\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern PG_MERGE_DO_NOTHING = Pattern.compile("\\bthen\\s+do\\s+nothing\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern PG_MERGE_ONLY = Pattern.compile("\\binto\\s+only\\s+", Pattern.CASE_INSENSITIVE);
	private static final Pattern PG_OVERRIDING = Pattern.compile("\\boverriding\\s+(?:system|user)\\s+value\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern PG_RETURNING = Pattern.compile("(?<![.\\w\\[\\]\"])returning\\s+(?![=,)]).*$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern MSSQL_OPTION = Pattern.compile("\\boption\\s*\\([^)]*\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern RENAME_TABLE_PATTERN = Pattern.compile("^rename\\s+table\\s+(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	
	private List<String> listInputTables = new ArrayList<>();
	private List<String> listOutputTables = new ArrayList<>();
	private List<String> listCreateTables = new ArrayList<>();
	private List<String> listCreateTempTables = new ArrayList<>();
	private List<String> listDropTables = new ArrayList<>();
	private List<String> listFunctions = new ArrayList<>();
	private List<RemoteTable> listRemoteTablesRead = new ArrayList<>();
	private List<RemoteTable> listRemoteTablesWritten = new ArrayList<>();
	private List<RemoteTable> listRemoteTablesCreated = new ArrayList<>();
	private String defaultSchema = null;
	private String defaultDatabase = null;
	private boolean schemaIsDatabase = false;
	/** false for CREATE TABLE AS SELECT ... WITH NO DATA / DEFINITION ONLY of the current statement */
	private boolean ctasWithData = true;
	private StringBuilder errorText = new StringBuilder();
	private long timeout = 10000l;
	private boolean throwExeptionInsteadOfErrorText = false;
	private String parsedSQLCode = null;
	
	public StrictSQLParser() {}
	
	/**
	 * CREATE [OR REPLACE] [TEMPORARY] TABLE [IF NOT EXISTS] t LIKE s [INCLUDING ...] (MySQL, Exasol, DB2, Snowflake)
	 * and CREATE TABLE t (LIKE s [INCLUDING ...], ...) (PostgreSQL): t is created.
	 * Only the structure of s is copied, s is not read.
	 * @return true if the statement is a CREATE TABLE LIKE
	 */
	private boolean analyseCreateTableLike(String sql) {
		Matcher m = CREATE_TABLE_LIKE_PATTERN.matcher(SimpleSQLParser.removeAllComments(sql).trim());
		if (m.find() == false) {
			return false;
		}
		if (m.group(1) != null) {
			addTable(listCreateTempTables, getFullQualifiedName(m.group(2)));
		} else {
			addTable(listCreateTables, getFullQualifiedName(m.group(2)));
		}
		return true;
	}

	/**
	 * Snowflake (also Databricks) COPY INTO:
	 * <ul>
	 * <li>load: COPY INTO table [(cols)] FROM {@stage | 'url' | (SELECT ... FROM @stage)} ...: the table is written</li>
	 * <li>unload: COPY INTO {@stage | 'url'} FROM {table | (SELECT ...)} ...: the tables are read</li>
	 * </ul>
	 * With VALIDATION_MODE the files are only checked, nothing is loaded.
	 * @return true if the statement is a COPY INTO
	 */
	private boolean analyseCopyInto(String sql) {
		String code = SimpleSQLParser.removeAllComments(sql).trim();
		Matcher m = COPY_INTO_PATTERN.matcher(code);
		if (m.find() == false) {
			return false;
		}
		String target = m.group(1);
		boolean unload = target.startsWith("@") || target.startsWith("'");
		String rest = code.substring(m.end()).trim();
		String source = null;
		if (rest.startsWith("(")) {
			String query = extractParenthesized(rest);
			StrictSQLParser nested = createNestedParser(defaultSchema);
			try {
				nested.parseStatementFromCode(normalizeSnowflakeSyntax(query));
			} catch (Exception e) {
				// the fallback of the nested parser has found the tables
			}
			for (String name : nested.listInputTables) {
				addTable(listInputTables, name);
			}
		} else {
			source = rest.split("[\\s;]")[0];
		}
		if (unload) {
			if (source != null && source.startsWith("@") == false && source.startsWith("'") == false) {
				addTable(listInputTables, getFullQualifiedName(source));
			}
		} else if (COPY_VALIDATION_MODE.matcher(code).find() == false) {
			addTable(listOutputTables, getFullQualifiedName(target));
		}
		return true;
	}

	/**
	 * Redshift (and PostgreSQL) COPY:
	 * <ul>
	 * <li>COPY table [(cols)] FROM {'s3://...' | 'dynamodb://...' | 'ssh manifest' | STDIN | 'file'} ...: the table is written
	 * (not with NOLOAD, which only checks the files)</li>
	 * <li>COPY table [(cols)] TO {'file' | STDOUT}: the table is read</li>
	 * <li>COPY (select ...) TO ...: the tables of the query are read</li>
	 * </ul>
	 * Snowflake COPY INTO is handled by analyseCopyInto.
	 * @return true if the statement is a COPY
	 */
	private boolean analyseCopy(String sql) {
		String code = SimpleSQLParser.removeAllComments(sql).trim();
		Matcher q = COPY_QUERY_PATTERN.matcher(code);
		if (q.find()) {
			String query = extractParenthesized(code.substring(q.end() - 1));
			StrictSQLParser nested = createNestedParser(defaultSchema);
			try {
				nested.parseStatementFromCode(query);
			} catch (Exception e) {
				// the fallback of the nested parser has found the tables
			}
			for (String name : nested.listInputTables) {
				addTable(listInputTables, name);
			}
			return true;
		}
		Matcher m = COPY_TABLE_PATTERN.matcher(code);
		if (m.find() == false) {
			return false;
		}
		String table = getFullQualifiedName(m.group(1));
		if ("to".equalsIgnoreCase(m.group(2))) {
			addTable(listInputTables, table);
		} else if (COPY_NOLOAD.matcher(code.substring(m.end())).find() == false) {
			addTable(listOutputTables, table);
		}
		return true;
	}

	/**
	 * Oracle multi table insert: INSERT {ALL | FIRST} [WHEN ... THEN] INTO t1 ... [ELSE] INTO t2 ... SELECT ...
	 * All targets are written, the tables of the final query are read.
	 * @return true if the statement is a multi table insert
	 */
	private boolean analyseInsertAll(String sql) {
		String code = SimpleSQLParser.removeAllComments(sql).trim();
		if (INSERT_ALL_PATTERN.matcher(code).find() == false) {
			return false;
		}
		// the query starts with the first SELECT or WITH outside parentheses and strings
		int queryStart = -1;
		int depth = 0;
		boolean inString = false;
		String lower = code.toLowerCase();
		for (int i = 0; i < code.length() && queryStart == -1; i++) {
			char c = code.charAt(i);
			if (c == '\'') {
				inString = !inString;
			} else if (inString == false) {
				if (c == '(') {
					depth++;
				} else if (c == ')') {
					depth--;
				} else if (depth == 0 && (i == 0 || Character.isLetterOrDigit(code.charAt(i - 1)) == false)
						&& (lower.startsWith("select", i) || lower.startsWith("with", i))) {
					int end = i + (lower.startsWith("select", i) ? 6 : 4);
					if (end >= code.length() || Character.isLetterOrDigit(code.charAt(end)) == false) {
						queryStart = i;
					}
				}
			}
		}
		String inserts = queryStart > 0 ? code.substring(0, queryStart) : code;
		Matcher t = INSERT_ALL_TARGET.matcher(inserts);
		while (t.find()) {
			addTable(listOutputTables, getFullQualifiedName(t.group(1)));
		}
		if (queryStart > 0) {
			StrictSQLParser nested = createNestedParser(defaultSchema);
			try {
				nested.parseStatementFromCode(code.substring(queryStart));
			} catch (Exception e) {
				// the fallback of the nested parser has found the tables
			}
			for (String name : nested.listInputTables) {
				addTable(listInputTables, name);
			}
		}
		return true;
	}

	/**
	 * Redshift UNLOAD ('select ...') TO 's3://...' ...: the tables of the query are read, the target is a file.
	 * Quotes inside the query are doubled ('') or escaped (\\').
	 * @return true if the statement is an UNLOAD
	 */
	private boolean analyseUnload(String sql) {
		String code = SimpleSQLParser.removeAllComments(sql).trim();
		Matcher m = UNLOAD_PATTERN.matcher(code);
		if (m.find() == false) {
			return false;
		}
		StringBuilder query = new StringBuilder();
		for (int i = m.end(); i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '\\' && i + 1 < code.length() && code.charAt(i + 1) == '\'') {
				query.append('\'');
				i++;
			} else if (c == '\'') {
				if (i + 1 < code.length() && code.charAt(i + 1) == '\'') {
					query.append('\'');
					i++;
				} else {
					break;
				}
			} else {
				query.append(c);
			}
		}
		if (query.toString().trim().isEmpty() == false) {
			StrictSQLParser nested = createNestedParser(defaultSchema);
			try {
				nested.parseStatementFromCode(query.toString());
			} catch (Exception e) {
				// the fallback of the nested parser has found the tables
			}
			for (String name : nested.listInputTables) {
				addTable(listInputTables, name);
			}
		}
		return true;
	}

	/**
	 * @param code starts with (
	 * @return the text inside the parentheses (quotes respected)
	 */
	private static String extractParenthesized(String code) {
		int depth = 0;
		boolean inString = false;
		for (int i = 0; i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '\'') {
				inString = !inString;
			} else if (inString == false) {
				if (c == '(') {
					depth++;
				} else if (c == ')') {
					depth--;
					if (depth == 0) {
						return code.substring(1, i);
					}
				}
			}
		}
		return code.substring(1);
	}

	/**
	 * MSSQL: [EXEC[UTE]] [sys.]sp_rename [@objname =] 'old', [@newname =] 'new' [, [@objtype =] 'OBJECT'].
	 * The table stays in its schema. Other object types (COLUMN, INDEX, ...) are ignored.
	 * @return true if the statement is a call of sp_rename
	 */
	private boolean analyseSpRename(String sql) {
		Matcher m = SP_RENAME_PATTERN.matcher(SimpleSQLParser.removeAllComments(sql).trim());
		if (m.find() == false) {
			return false;
		}
		String objName = null;
		String newName = null;
		String objType = null;
		List<String> args = splitArguments(m.group(1));
		for (int i = 0; i < args.size(); i++) {
			String arg = args.get(i).trim();
			String param = null;
			if (arg.startsWith("@")) {
				int pos = arg.indexOf('=');
				if (pos > 0) {
					param = arg.substring(1, pos).trim().toLowerCase();
					arg = arg.substring(pos + 1).trim();
				}
			}
			String value = unquoteArgument(arg);
			if ("objname".equals(param) || (param == null && i == 0)) {
				objName = value;
			} else if ("newname".equals(param) || (param == null && i == 1)) {
				newName = value;
			} else if ("objtype".equals(param) || (param == null && i == 2)) {
				objType = value;
			}
		}
		if (objName != null && newName != null && (objType == null || "OBJECT".equalsIgnoreCase(objType))) {
			addRename(objName, newName, true);
		}
		return true;
	}

	private static List<String> splitArguments(String code) {
		List<String> args = new ArrayList<>();
		StringBuilder sb = new StringBuilder();
		boolean inString = false;
		for (int i = 0; i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '\'') {
				inString = !inString;
			} else if (inString == false && (c == ',' || c == ';')) {
				args.add(sb.toString());
				sb.setLength(0);
				if (c == ';') {
					return args;
				}
				continue;
			}
			sb.append(c);
		}
		if (sb.toString().trim().isEmpty() == false) {
			args.add(sb.toString());
		}
		return args;
	}

	private static String unquoteArgument(String arg) {
		String value = arg.trim();
		if ((value.startsWith("N'") || value.startsWith("n'")) && value.length() > 1) {
			value = value.substring(1);
		}
		if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
			value = value.substring(1, value.length() - 1).replace("''", "'");
		}
		return value.trim();
	}

	/**
	 * A renamed table is dropped with its old name and created with its new name.
	 * @param oldName the table renamed
	 * @param newName the new name
	 * @param keepSchema ALTER TABLE s.a RENAME TO b: the table stays in schema s (Oracle, PostgreSQL),
	 * with RENAME TABLE an unqualified new name is in the default schema (MySQL, Exasol)
	 */
	private void addRename(String oldName, String newName, boolean keepSchema) {
		String oldQualified = getFullQualifiedName(oldName);
		String newQualified;
		int pos = oldQualified.lastIndexOf('.');
		if (keepSchema && newName.indexOf('.') == -1 && pos > 0) {
			newQualified = SQLCodeUtil.cleanupEnclosures(oldQualified.substring(0, pos + 1) + SQLCodeUtil.cleanupEnclosures(newName));
		} else {
			newQualified = getFullQualifiedName(newName);
		}
		addTable(listDropTables, oldQualified);
		addTable(listCreateTables, newQualified);
	}
	
	private String getFullQualifiedName(String name) {
		if (defaultSchema != null) {
			int pos = name.indexOf(".");
			if (pos == -1) {
				return SQLCodeUtil.cleanupEnclosures(defaultSchema + "." + name);
			} else {
				return SQLCodeUtil.cleanupEnclosures(name);
			}
		} else {
			return SQLCodeUtil.cleanupEnclosures(name);
		}
	}
	
	public void reset() {
		listInputTables = new ArrayList<>();
		listOutputTables = new ArrayList<>();
		listCreateTables = new ArrayList<>();
		listCreateTempTables = new ArrayList<>();
		listDropTables = new ArrayList<>();
		listFunctions = new ArrayList<>();
		listRemoteTablesRead = new ArrayList<>();
		listRemoteTablesWritten = new ArrayList<>();
		listRemoteTablesCreated = new ArrayList<>();
		errorText = new StringBuilder();
		parsedSQLCode = null;
	}
	
	public String getParserErrorLog() {
		if (errorText.length() > 0) {
			return errorText.toString();
		} else {
			return null;
		}
	}
	
	public void parseScriptFromFile(String scriptPath) throws Exception {
		parseScriptFromCode(SQLCodeUtil.readContentfromFile(scriptPath, null));
	}
	
	private static boolean containsIgnoreCase(List<String> list, String name) {
		for (String n : list) {
			if (n.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}
	
	/**
	 * Adds the table once (case ignored), temporary tables of the script are not added
	 */
	/**
	 * @return true for MSSQL temporary tables (#t, ##t, also with the default schema in front)
	 */
	private static boolean isMssqlTempTable(String name) {
		int pos = name.lastIndexOf('.');
		return name.substring(pos + 1).startsWith("#");
	}

	private void addTable(List<String> list, String name) {
		if (name == null || name.trim().isEmpty()) {
			return;
		}
		if (list != listCreateTempTables && (containsIgnoreCase(listCreateTempTables, name) || isMssqlTempTable(name))) {
			return;
		}
		if (containsIgnoreCase(list, name) == false) {
			list.add(name);
		}
	}
	
	/**
	 * Fallback for a statement JSqlParser cannot parse: finds the tables with regular expressions
	 * @param sql the statement
	 */
	public void parseStatementFromCodeSimple(String sql) {
		if (sql == null || sql.trim().isEmpty()) {
			return;
		}
		if (analyseSpRename(sql) || analyseCreateTableLike(sql) || analyseCopyInto(sql) || analyseUnload(sql) || analyseCopy(sql) || analyseInsertAll(sql)) {
			return;
		}
		if (CTAS_DATA_CLAUSE.matcher(sql).find()) {
			sql = removeCtasDataClause(sql);
		}
		sql = normalizeInsertOverwrite(sql);
		sql = removeOnConflict(sql);
		sql = normalizeSnowflakeSyntax(sql);
		sql = normalizeMerge(sql);
		for (String name : SimpleSQLParser.findFromTables(sql)) {
			if (name.equalsIgnoreCase("dual") == false) {
				addTable(listInputTables, getFullQualifiedName(name));
			}
		}
		if (SimpleSQLParser.removeAllComments(sql).trim().toLowerCase().startsWith("merge")) {
			// MERGE ... USING source: a table, not a query or a Snowflake stage (@stage, already replaced by dual)
			Matcher using = MERGE_USING_TABLE.matcher(sql);
			if (using.find() && using.group(1).startsWith("@") == false && using.group(1).equalsIgnoreCase("dual") == false) {
				addTable(listInputTables, getFullQualifiedName(using.group(1)));
			}
		}
		String code = SimpleSQLParser.removeAllComments(sql).trim().toLowerCase();
		if (code.startsWith("insert") || code.startsWith("update") || code.startsWith("merge")
				|| code.startsWith("replace") || code.startsWith("upsert")) {
			String tableName = SimpleSQLParser.findInsertUpdateTables(sql);
			if (tableName != null) {
				addTable(listOutputTables, getFullQualifiedName(tableName));
			}
		}
		Matcher drop = DROP_TABLE_PATTERN.matcher(code);
		if (drop.find()) {
			addTable(listDropTables, getFullQualifiedName(drop.group(1)));
		}
		Matcher selectInto = SELECT_INTO_PATTERN.matcher(code);
		if (selectInto.find()) {
			String name = selectInto.group(2);
			if (name.startsWith("@") == false && name.startsWith(":") == false
					&& name.equals("outfile") == false && name.equals("dumpfile") == false) {
				if (selectInto.group(1) != null && selectInto.group(1).startsWith("temp") || name.startsWith("#")) {
					addTable(listCreateTempTables, getFullQualifiedName(name));
				} else {
					// SELECT INTO creates and fills the table
					addTable(listCreateTables, getFullQualifiedName(name));
					addTable(listOutputTables, getFullQualifiedName(name));
				}
			}
		}
		Matcher alterRename = ALTER_RENAME_PATTERN.matcher(code);
		if (alterRename.find()) {
			addRename(alterRename.group(1), alterRename.group(2), true);
		}
		Matcher renameTable = RENAME_TABLE_PATTERN.matcher(code);
		if (renameTable.find()) {
			for (String pair : renameTable.group(1).split(",")) {
				String[] names = pair.trim().replaceAll(";\\s*$", "").split("(?i)\\s+to\\s+");
				if (names.length == 2) {
					addRename(names[0].trim(), names[1].trim(), false);
				}
			}
		}
		addTable(listCreateTables, qualifyIfNotNull(SimpleSQLParser.findCreateViewName(sql)));
		String createdTable = qualifyIfNotNull(SimpleSQLParser.findCreateTableName(sql));
		addTable(listCreateTables, createdTable);
		if (createdTable != null && ctasWithData && CTAS_PATTERN.matcher(code).find()) {
			// CREATE TABLE AS SELECT fills the table
			addTable(listOutputTables, createdTable);
		}
	}

	/**
	 * Hive, Spark, Databricks, Snowflake: INSERT OVERWRITE [INTO] [TABLE] t [PARTITION (...) [IF NOT EXISTS]] and
	 * INSERT INTO TABLE t become INSERT INTO t, which JSqlParser knows. INSERT OVERWRITE [LOCAL] DIRECTORY '...'
	 * writes a file: only its select remains.
	 */
	static String normalizeInsertOverwrite(String sql) {
		String result = INSERT_DIRECTORY_PATTERN.matcher(sql).replaceAll("");
		result = INSERT_OVERWRITE_PATTERN.matcher(result).replaceAll("INSERT INTO ");
		result = INSERT_PARTITION_PATTERN.matcher(result).replaceAll("$1");
		return result;
	}

	/**
	 * PostgreSQL INSERT ... ON CONFLICT [(target)] [ON CONSTRAINT c] DO NOTHING | DO UPDATE SET ...:
	 * JSqlParser fails with a join directly before it or an expression as target and does not see
	 * subqueries in DO UPDATE. The clause is removed, the tables of its subqueries are read.
	 */
	private String removeOnConflict(String sql) {
		String code = SimpleSQLParser.removeAllComments(sql).trim().toLowerCase();
		if (code.startsWith("insert") == false && code.startsWith("with") == false) {
			return sql;
		}
		Matcher m = ON_CONFLICT_PATTERN.matcher(sql);
		if (m.find() == false) {
			return sql;
		}
		for (String name : SimpleSQLParser.findFromTables(sql.substring(m.end()))) {
			addTable(listInputTables, getFullQualifiedName(name));
		}
		return sql.substring(0, m.start());
	}

	/**
	 * MERGE parts of T-SQL, PostgreSQL and DB2 JSqlParser does not know, replaced because only the tables matter.
	 * DB2: ELSE IGNORE is removed, THEN SIGNAL SQLSTATE ... becomes THEN DO NOTHING (see PostgreSQL),
	 * USING TABLE (select) becomes USING (select): JSqlParser takes it as table function and loses its tables.
	 * PostgreSQL: THEN DO NOTHING becomes THEN DELETE (WHEN MATCHED) or an INSERT without table (WHEN NOT MATCHED), INTO ONLY t becomes INTO t,
	 * OVERRIDING SYSTEM|USER VALUE and RETURNING ... are removed.
	 * T-SQL:
	 * TOP (n) [PERCENT] and table hints (WITH (HOLDLOCK)) are removed, MERGE without INTO gets INTO,
	 * WHEN NOT MATCHED BY TARGET becomes WHEN NOT MATCHED, WHEN NOT MATCHED BY SOURCE (changes the target
	 * like WHEN MATCHED) becomes WHEN MATCHED, INSERT DEFAULT VALUES gets a value list, OPTION (...) is removed.
	 * The OUTPUT clause is removed, its INTO table (not a table variable or temporary table) is written.
	 */
	private String normalizeMerge(String sql) {
		if (MSSQL_MERGE_START.matcher(SimpleSQLParser.removeAllComments(sql).trim()).find() == false) {
			return sql;
		}
		String result = MSSQL_MERGE_TOP.matcher(sql).replaceAll("MERGE");
		result = MSSQL_MERGE_WITHOUT_INTO.matcher(result).replaceAll("MERGE INTO ");
		result = MSSQL_TABLE_HINT.matcher(result).replaceAll("");
		result = MSSQL_NOT_MATCHED_BY_TARGET.matcher(result).replaceAll("NOT MATCHED");
		result = MSSQL_NOT_MATCHED_BY_SOURCE.matcher(result).replaceAll("MATCHED");
		result = MSSQL_DEFAULT_VALUES.matcher(result).replaceAll("INSERT (default_values) VALUES (NULL)");
		result = MSSQL_OPTION.matcher(result).replaceAll("");
		result = DB2_MERGE_ELSE_IGNORE.matcher(result).replaceAll("");
		result = DB2_MERGE_SIGNAL.matcher(result).replaceAll("$1DO NOTHING");
		result = DB2_MERGE_USING_TABLE.matcher(result).replaceAll("USING (");
		result = PG_MERGE_NOT_MATCHED_DO_NOTHING.matcher(result).replaceAll("$1INSERT (do_nothing) VALUES (NULL)");
		result = PG_MERGE_DO_NOTHING.matcher(result).replaceAll("THEN DELETE");
		result = PG_MERGE_ONLY.matcher(result).replaceAll("INTO ");
		result = PG_OVERRIDING.matcher(result).replaceAll("");
		result = PG_RETURNING.matcher(result).replaceAll("");
		Matcher output = MSSQL_OUTPUT.matcher(result);
		if (output.find()) {
			Matcher into = MSSQL_OUTPUT_INTO.matcher(output.group(1));
			if (into.find() && into.group(1).startsWith("@") == false) {
				addTable(listOutputTables, getFullQualifiedName(into.group(1)));
			}
			result = result.substring(0, output.start());
		}
		return result;
	}

	/**
	 * Snowflake syntax JSqlParser does not know, removed because only the tables matter:
	 * <ul>
	 * <li>stages (FROM @stage/path (FILE_FORMAT => ..., PATTERN => ...), also in JOIN and USING) become dual,
	 * which is no table: a stage is a file</li>
	 * <li>JSON paths (col:name, col:"Name".items[0].id, $1:name) are removed, casts (::) are kept</li>
	 * <li>t.$1 becomes t.c1</li>
	 * </ul>
	 * String literals stay unchanged.
	 */
	static String normalizeSnowflakeSyntax(String sql) {
		if (sql.indexOf('@') == -1 && sql.indexOf(':') == -1 && sql.indexOf('$') == -1) {
			return sql;
		}
		String result = SNOWFLAKE_STAGE.matcher(sql).replaceAll("$1$2dual");
		result = SNOWFLAKE_STAGE_OPTIONS.matcher(result).replaceAll("$1");
		StringBuilder sb = new StringBuilder();
		int start = 0;
		boolean inString = false;
		for (int i = 0; i < result.length(); i++) {
			if (result.charAt(i) == '\'') {
				if (inString == false) {
					sb.append(replaceSnowflakeCode(result.substring(start, i)));
					start = i;
					inString = true;
				} else if (i + 1 < result.length() && result.charAt(i + 1) == '\'') {
					i++; // escaped quote
				} else {
					sb.append(result, start, i + 1);
					start = i + 1;
					inString = false;
				}
			}
		}
		if (inString) {
			sb.append(result.substring(start));
		} else {
			sb.append(replaceSnowflakeCode(result.substring(start)));
		}
		return sb.toString();
	}

	private static String replaceSnowflakeCode(String code) {
		String result = SNOWFLAKE_JSON_PATH.matcher(code).replaceAll("");
		return SNOWFLAKE_QUALIFIED_POSITION.matcher(result).replaceAll(".c$1");
	}

	/**
	 * Snowflake MERGE: WHEN MATCHED THEN UPDATE ALL BY NAME and WHEN NOT MATCHED THEN INSERT ALL BY NAME
	 * are not known by JSqlParser. They are replaced by operations without tables (only the tables matter here).
	 */
	static String normalizeSnowflakeMerge(String sql) {
		if (SimpleSQLParser.removeAllComments(sql).trim().toLowerCase().startsWith("merge") == false) {
			return sql;
		}
		String result = MERGE_UPDATE_ALL_BY_NAME.matcher(sql).replaceAll("DELETE");
		return MERGE_INSERT_ALL_BY_NAME.matcher(result).replaceAll("INSERT (all_by_name) VALUES (NULL)");
	}

	/**
	 * Hive multi insert: FROM source INSERT OVERWRITE TABLE t1 SELECT ... INSERT INTO TABLE t2 SELECT ...
	 * The targets are written, the tables of the FROM clause are read.
	 * @return true if the statement is a multi insert
	 */
	private boolean analyseMultiInsert(String sql) throws Exception {
		String code = SimpleSQLParser.removeAllComments(sql).trim();
		Matcher m = MULTI_INSERT_PATTERN.matcher(code);
		if (m.find() == false) {
			return false;
		}
		StrictSQLParser source = createNestedParser(defaultSchema);
		try {
			source.parseStatementFromCode("select * from " + m.group(1));
		} catch (Exception e) {
			// the fallback of the nested parser has found the tables
		}
		for (String name : source.listInputTables) {
			addTable(listInputTables, name);
		}
		Matcher t = MULTI_INSERT_TARGET_PATTERN.matcher(code);
		while (t.find()) {
			String name = t.group(1);
			if (name.equalsIgnoreCase("directory") == false && name.equalsIgnoreCase("local") == false) {
				addTable(listOutputTables, getFullQualifiedName(name));
			}
		}
		return true;
	}

	/**
	 * CREATE TABLE ... AS SELECT ... [WITH [NO] DATA | DEFINITION ONLY] (PostgreSQL, DB2, Exasol, Redshift):
	 * removes the clause JSqlParser does not know and remembers if the table is filled.
	 */
	private String removeCtasDataClause(String sql) {
		ctasWithData = true;
		if (SimpleSQLParser.removeAllComments(sql).trim().toLowerCase().startsWith("create") == false) {
			return sql;
		}
		Matcher m = CTAS_DATA_CLAUSE.matcher(sql);
		if (m.find()) {
			String clause = m.group(1).toLowerCase();
			ctasWithData = m.group(2) == null && clause.startsWith("definition") == false;
			return sql.substring(0, m.start());
		}
		return sql;
	}
	
	private String qualifyIfNotNull(String name) {
		return name != null ? getFullQualifiedName(name) : null;
	}
	
	public void parseStatementFromCode(String sql) throws Exception {
		if (sql == null || sql.trim().isEmpty()) {
			throw new IllegalArgumentException("SQL statement code cannot be null or empty");
		}
		if (analyseSpRename(sql) || analyseCreateTableLike(sql) || analyseCopyInto(sql) || analyseUnload(sql) || analyseCopy(sql) || analyseInsertAll(sql)) {
			parsedSQLCode = sql;
			return;
		}
		if (ExasolImportExportParser.isImportOrExport(sql)) {
			// Exasol IMPORT and EXPORT are not known by JSqlParser
			parsedSQLCode = sql;
			analyseImportExport(sql);
			return;
		}
		sql = removeCtasDataClause(sql);
		if (analyseMultiInsert(sql)) {
			parsedSQLCode = sql;
			return;
		}
		sql = normalizeInsertOverwrite(sql);
		sql = removeOnConflict(sql);
		sql = normalizeSnowflakeMerge(sql);
		sql = normalizeSnowflakeSyntax(sql);
		sql = normalizeMerge(sql);
		parsedSQLCode = SQLCodeUtil.removeDisturbingTerms(
								SQLCodeUtil.removeIntoFromSelect(
								SQLCodeUtil.replaceHashCommentsAndAssignments(
								SQLCodeUtil.removeBraketsAroundNumbers(
								SQLCodeUtil.cleanupEmptyLines(sql)))));
		Statements statements = null;
		try {
			statements = parse(parsedSQLCode);
		} catch (Exception e) {
			String message = e.getMessage();
			if (message != null && message.contains("unexpected token: \"@\"")) {
				parsedSQLCode = parsedSQLCode.replace("@", ":");
				try {
					statements = parse(parsedSQLCode);
				} catch (Exception e2) {
					parseStatementFromCodeSimple(parsedSQLCode);
					throw e2;
				}
			} else {
				parseStatementFromCodeSimple(parsedSQLCode);
				throw e;
			}
		}
		for (Statement stmt : statements) {
			analyseStatement(stmt);
		}
	}
	
	/**
	 * Exasol IMPORT / EXPORT: the local tables go to the lists of this parser,
	 * the tables of the other database (EXA, ORA, JDBC) to the remote lists.
	 * The statements inside (EXPORT (select ...), STATEMENT '...', CREATED BY '...') are parsed too.
	 */
	private void analyseImportExport(String sql) throws Exception {
		ExasolImportExportParser p = new ExasolImportExportParser();
		p.parse(sql);
		Exception error = null;
		for (String name : p.getLocalRead()) {
			addTable(listInputTables, getFullQualifiedName(name));
		}
		for (String name : p.getLocalWritten()) {
			addTable(listOutputTables, getFullQualifiedName(name));
		}
		for (String query : p.getLocalQueries()) {
			StrictSQLParser local = createNestedParser(defaultSchema);
			try {
				local.parseStatementFromCode(query);
			} catch (Exception e) {
				error = e;
			}
			for (String name : local.listInputTables) {
				addTable(listInputTables, name);
			}
		}
		if (p.getRemoteType() != null) {
			for (String name : p.getRemoteRead()) {
				addRemoteTable(listRemoteTablesRead, p, name);
			}
			for (String name : p.getRemoteWritten()) {
				addRemoteTable(listRemoteTablesWritten, p, name);
			}
			for (String statement : p.getRemoteStatements()) {
				// the default schema of the remote database is set later with its location
				StrictSQLParser remote = createNestedParser(null);
				try {
					remote.parseStatementFromCode(statement);
				} catch (Exception e) {
					error = e;
				}
				for (String name : remote.listInputTables) {
					addRemoteTable(listRemoteTablesRead, p, name);
				}
				for (String name : remote.listOutputTables) {
					addRemoteTable(listRemoteTablesWritten, p, name);
				}
				for (String name : remote.listCreateTables) {
					addRemoteTable(listRemoteTablesCreated, p, name);
				}
			}
		}
		if (error != null) {
			throw error;
		}
	}
	
	private StrictSQLParser createNestedParser(String schema) {
		StrictSQLParser nested = new StrictSQLParser();
		nested.setDefaultSchema(schema);
		nested.setTimeout(timeout);
		return nested;
	}
	
	private static void addRemoteTable(List<RemoteTable> list, ExasolImportExportParser p, String name) {
		RemoteTable t = new RemoteTable(p.getRemoteType(), p.getConnection(), p.isConnectionName(), p.getUser(), SQLCodeUtil.cleanupEnclosures(name));
		if (list.contains(t) == false) {
			list.add(t);
		}
	}
	
	/**
	 * Parses with timeout. The executor gets a daemon thread and is shut down:
	 * the parser does not stop when interrupted, after a timeout its thread must not keep the JVM alive.
	 */
	private Statements parse(String code) throws Exception {
		ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "StrictSQLParser");
			t.setDaemon(true);
			return t;
		});
		try {
			CCJSqlParser parser = new CCJSqlParser(new StringProvider(code))
					.withTimeOut(timeout)
					.withAllowComplexParsing(true)
					.withSquareBracketQuotation(true);
			return CCJSqlParserUtil.parseStatements(parser, executor);
		} finally {
			executor.shutdownNow();
		}
	}
	
	private void analyseStatement(Statement stmt) {
		if (stmt instanceof Alter) {
			Alter alter = (Alter) stmt;
			if (alter.getAlterExpressions() != null) {
				for (AlterExpression e : alter.getAlterExpressions()) {
					if (e.getOperation() == AlterOperation.RENAME_TABLE && e.getNewTableName() != null) {
						addRename(alter.getTable().getFullyQualifiedName(), e.getNewTableName(), true);
					}
				}
			}
			return;
		}
		if (stmt instanceof RenameTableStatement) {
			for (Map.Entry<Table, Table> e : ((RenameTableStatement) stmt).getTableNames()) {
				addRename(e.getKey().getFullyQualifiedName(), e.getValue().getFullyQualifiedName(), false);
			}
			return;
		}
		if (stmt instanceof Drop) {
			Drop drop = (Drop) stmt;
			if ("TABLE".equalsIgnoreCase(drop.getType()) && drop.getName() != null) {
				addTable(listDropTables, getFullQualifiedName(drop.getName().getFullyQualifiedName()));
			}
			return;
		}
		if ((stmt instanceof Insert || stmt instanceof Update || stmt instanceof Upsert || stmt instanceof Merge
				|| stmt instanceof Delete || stmt instanceof Truncate || stmt instanceof Select
				|| stmt instanceof CreateTable || stmt instanceof CreateView) == false) {
			return;
		}
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		// temporary tables first: they are excluded from the other lists
		for (String tableName : tablesNamesFinder.getListTableNamesTemp()) {
			addTable(listCreateTempTables, getFullQualifiedName(tableName));
		}
		for (String tableName : tablesNamesFinder.getListTableNamesCreate()) {
			addTable(listCreateTables, getFullQualifiedName(tableName));
			if (stmt instanceof CreateTable && ((CreateTable) stmt).getSelect() != null && ctasWithData) {
				// CREATE TABLE AS SELECT fills the table
				addTable(listOutputTables, getFullQualifiedName(tableName));
			}
		}
		for (String tableName : tablesNamesFinder.getListTableNamesOutput()) {
			addTable(listOutputTables, getFullQualifiedName(tableName));
		}
		for (String tableName : tablesNamesFinder.getListTableNamesInput()) {
			addTable(listInputTables, getFullQualifiedName(tableName));
		}
		for (String name : tablesNamesFinder.getListFunctionSignatures()) {
			if (listFunctions.contains(name) == false) {
				listFunctions.add(name);
			}
		}
	}
	
	public void parseScriptFromCode(String sqlScriptCode) throws Exception {
		SimpleSQLParser sp = new SimpleSQLParser();
		sp.parseScript(sqlScriptCode);
		List<SQLStatement> list = sp.getStatements();
		int index = 0;
		for (SQLStatement stat : list) {
			try {
				index++;
				parseStatementFromCode(stat.getSQL());
			} catch (Exception e) {
				String message = "Statement #" + index + " starting at line: " + stat.getStartLineNumber() + " SQL:\n" + stat.getSQL() + "\nfails: " + e.getMessage();
				if (throwExeptionInsteadOfErrorText) {
					throw new Exception(message, e);
				} else {
					if (errorText.length() > 0) {
						errorText.append("\n##############################\n");
					}
					errorText.append(message);
					StringWriter sw = new StringWriter();
					PrintWriter pw = new PrintWriter(sw);
					e.printStackTrace(pw);
					errorText.append("\nStacktrace:\n");
					errorText.append(sw.toString());
				}
			}
		}
	}
	
	/**
	 * @return tables read, the names split into database, schema and table (see {@link SQLTable#parse(String, boolean, String)})
	 */
	public List<SQLTable> getTablesRead() {
		return toSQLTables(listInputTables);
	}

	/**
	 * @return tables written, the names split into database, schema and table
	 */
	public List<SQLTable> getTablesWritten() {
		return toSQLTables(listOutputTables);
	}

	/**
	 * @return tables created, the names split into database, schema and table
	 */
	public List<SQLTable> getTablesCreated() {
		return toSQLTables(listCreateTables);
	}

	/**
	 * @return tables dropped (DROP TABLE, old name of a rename), temporary tables of the script are not listed,
	 * the names split into database, schema and table
	 */
	public List<SQLTable> getTablesDropped() {
		return toSQLTables(listDropTables);
	}

	/**
	 * @return tables read as database.schema.table, the parts database and schema only if known
	 */
	public List<String> getAbsoluteTablesRead() {
		return toAbsoluteNames(getTablesRead());
	}

	/**
	 * @return tables written as database.schema.table, the parts database and schema only if known
	 */
	public List<String> getAbsoluteTablesWritten() {
		return toAbsoluteNames(getTablesWritten());
	}

	/**
	 * @return tables created as database.schema.table, the parts database and schema only if known
	 */
	public List<String> getAbsoluteTablesCreated() {
		return toAbsoluteNames(getTablesCreated());
	}

	/**
	 * @return tables dropped as database.schema.table, the parts database and schema only if known
	 */
	public List<String> getAbsoluteTablesDropped() {
		return toAbsoluteNames(getTablesDropped());
	}

	private static List<String> toAbsoluteNames(List<SQLTable> tables) {
		List<String> list = new ArrayList<>();
		for (SQLTable t : tables) {
			list.add(t.getAbsoluteName());
		}
		return list;
	}

	private List<SQLTable> toSQLTables(List<String> names) {
		List<SQLTable> list = new ArrayList<>();
		for (String name : names) {
			SQLTable t = SQLTable.parse(name, schemaIsDatabase, defaultDatabase);
			if (list.contains(t) == false) {
				list.add(t);
			}
		}
		return list;
	}

	/** @return tables of another database read by an Exasol IMPORT */
	public List<RemoteTable> getRemoteTablesRead() {
		return listRemoteTablesRead;
	}

	/** @return tables of another database written by an Exasol EXPORT */
	public List<RemoteTable> getRemoteTablesWritten() {
		return listRemoteTablesWritten;
	}

	/** @return tables of another database created by an Exasol EXPORT (CREATED BY) */
	public List<RemoteTable> getRemoteTablesCreated() {
		return listRemoteTablesCreated;
	}

	public String getDefaultSchema() {
		return defaultSchema;
	}

	public void setDefaultSchema(String defaultSchema) {
		if (defaultSchema != null && defaultSchema.trim().isEmpty() == false) {
			this.defaultSchema = defaultSchema;
		}
	}

	public String getDefaultDatabase() {
		return defaultDatabase;
	}

	/**
	 * @param defaultDatabase the database of the tables written without database (e.g. of the connection), used by the getTables... methods
	 */
	public void setDefaultDatabase(String defaultDatabase) {
		if (defaultDatabase != null && defaultDatabase.trim().isEmpty() == false) {
			this.defaultDatabase = defaultDatabase.trim();
		} else {
			this.defaultDatabase = null;
		}
	}

	public boolean isSchemaIsDatabase() {
		return schemaIsDatabase;
	}

	/**
	 * @param schemaIsDatabase true for databases where database and schema are the same (MySQL, MariaDB):
	 * the getTables... methods take database.table instead of schema.table
	 */
	public void setSchemaIsDatabase(boolean schemaIsDatabase) {
		this.schemaIsDatabase = schemaIsDatabase;
	}

	public long getTimeout() {
		return timeout;
	}

	public void setTimeout(Long timeout) {
		if (timeout != null) {
			this.timeout = timeout;
		}
	}

	public boolean isThrowExeptionInsteadOfErrorText() {
		return throwExeptionInsteadOfErrorText;
	}

	public void setThrowExeptionInsteadOfErrorText(boolean throwExeptionInsteadOfErrorText) {
		this.throwExeptionInsteadOfErrorText = throwExeptionInsteadOfErrorText;
	}

	public String getParsedSQLCode() {
		return parsedSQLCode;
	}

	public void setParsedSQLCode(String parsedSQLCode) {
		this.parsedSQLCode = parsedSQLCode;
	}
	
}
