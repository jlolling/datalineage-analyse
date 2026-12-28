package de.jlo.analyse.sql;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.Test;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.create.table.CreateTable;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.truncate.Truncate;
import net.sf.jsqlparser.statement.update.Update;

public class TestStrictSQLParser {

	@Test
	public void testSelectsStrict() throws Exception {
		String sql1 = "with ws1 as (\n"
				    + "    select schema_c.function1(x) as alias_x from schema_c.table_c a\n"
				    + "), \n"
				    + "ws2 as (\n"
				    + "    select y from schema_d.table_d as b\n"
				    + ") \n"
				    + "select \n"
				    + "    a as alias_a, \n"
				    + "    b as alias_b, \n"
				    + "    (select c from schema_e.table_e) as alias_c \n"
				    + "from schema_a.table_1 ta \n"
				    + "join schema_b.table_b tb using(c)\n"
				    + "join ws1 using(c)"
				    + "where ta.field = @var1";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(5, tableList.size());
		List<String> functionNames = tablesNamesFinder.getListFunctionSignatures();
		for (String f : functionNames) {
			System.out.println(f);
		}
		assertEquals(1, functionNames.size());
	}

	@Test
	public void testCreateTableFromSelectStrict() throws Exception {
		String sql1 = "CREATE TABLE new_tbl as SELECT * FROM `orig_tbls`";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList2 = tablesNamesFinder.getListTableNamesCreate();
		for (String t : tableList2) {
			System.out.println(t);
		}
		assertEquals(1, tableList2.size());
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
	}
	
	@Test
	public void testIgnoreDummyTableFromSelectStrict() throws Exception {
		String sql1 = "SELECT * FROM dual";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(0, tableList.size());
	}

	@Test
	public void testCreateTempoTableFromSelectStrict0() throws Exception {
		String sql1 = "CREATE TEMPORARY TABLE IF NOT EXISTS new_tbl as SELECT * FROM `orig_tbls`";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList2 = tablesNamesFinder.getListTableNamesCreate();
		for (String t : tableList2) {
			System.out.println(t);
		}
		assertEquals(0, tableList2.size());
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
		tableList = tablesNamesFinder.getListTableNamesTemp();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
	}

	@Test
	public void testCreateTempoTableFromSelectStrict() throws Exception {
		String sql1 = "CREATE TEMPORARY TABLE IF NOT EXISTS new_tbl as SELECT * FROM `orig_tbls`";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList2 = p.getAbsoluteTablesCreated();
		for (String t : tableList2) {
			System.out.println(t);
		}
		assertEquals("create", 0, tableList2.size());
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("input", 1, tableList.size());
	}

	@Test
	public void testCreateTempoTableFromSelectStrictPreventTemp() throws Exception {
		String sql1 = "CREATE TEMPORARY TABLE IF NOT EXISTS temp_tbl as SELECT * FROM `orig_tbls`;\n"
				+ "select * from temp_tbl;\n"
				+ "select * from any_table;";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> listTables = p.getAbsoluteTablesCreated();
		for (String name : listTables) {
			System.out.println(name);
		}
		assertEquals("create", 0, listTables.size());
		listTables = p.getAbsoluteTablesRead();
		for (String name : listTables) {
			System.out.println(name);
		}
		assertEquals("input", 2, listTables.size());
	}

	@Test
	public void testRemoveEmptyLines() throws IOException {
		String test = "insert into schema_b.table_ins\n"
				+ "-- comment\n"
				+ "\n\n\n"
				+ "with ws1 as (\n";
		String expected =  "insert into schema_b.table_ins\n"
				+ "-- comment\n"
				+ "\n"
				+ "with ws1 as (";
		String actual = SQLCodeUtil.cleanupEmptyLines(test);
		assertEquals("not match", expected, actual);
	}

	@Test
	public void testScriptStrict0() throws Exception {
		String sql1 = "set @var1 = '1234';\n"
				+ ""
				+ "insert into schema_b.table_ins\n"
				+ "-- comment\n"
				+ "\n"
				+ "with ws1 as (\n"
			    + "    select schema_c.function1(x) as alias_x from schema_c.table_with1 a\n"
			    + "), \n"
			    + "ws2 as (\n"
			    + "    select y from schema_d.table_with2 b\n"
			    + ") \n"
			    + "select \n"
			    + "    a as alias_a, \n"
			    + "    b as alias_b, \n"
			    + "    (select c from schema_e.table_sel1) as alias_c \n"
			    + "from schema_a.table_sel2 ta \n"
			    + "join schema_b.table_sel3 tb using(c)\n"
			    + "join ws1 using(c)"
			    + "where ta.field = @var1;\n"
			    + ""
			    + "create table table_cr1 (field1 varchar, field2 varchar) engine InnoDB;\n";
		List<Statement> list = CCJSqlParserUtil.parseStatements(sql1);
		for (Statement stmt : list) {
			if (stmt instanceof Select || stmt instanceof Insert || stmt instanceof Update || stmt instanceof Delete || stmt instanceof Truncate) {
				System.out.println(stmt.toString());
				System.out.println("========================");
				TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
				tablesNamesFinder.analyse(stmt);
				List<String> tableListIn = tablesNamesFinder.getListTableNamesInput();
				for (String t : tableListIn) {
					System.out.println(t);
				}
				assertEquals("input", 5, tableListIn.size());
				List<String> tableListOut = tablesNamesFinder.getListTableNamesOutput();
				for (String t : tableListOut) {
					System.out.println(t);
				}
				assertEquals("output", 1, tableListOut.size());
				List<String> functionNames = tablesNamesFinder.getListFunctionSignatures();
				for (String f : functionNames) {
					System.out.println(f);
				}
				assertEquals("function", 1, functionNames.size());
			} else if (stmt instanceof CreateTable) {
				System.out.println(stmt.toString());
				System.out.println("========================");
				TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
				tablesNamesFinder.analyse(stmt);
				List<String> tableListCreate = tablesNamesFinder.getListTableNamesCreate();
				for (String t : tableListCreate) {
					System.out.println(t);
				}
				assertEquals("create", 1, tableListCreate.size());
			}
		}
	}

	@Test
	public void testScriptStrict() throws Exception {
		String sql1 = "set var1='1234';\n"
				+ "update `table_upd` set x=y;\n"
				+ "insert into schema_b.table_ins\n\n\n"
				+ "with ws1 as (\n"
			    + "    select schema_c.function1(x) as alias_x from schema_c.table_with1 a\n"
			    + "), \n"
			    + "ws2 as (\n"
			    + "    select y from schema_d.table_with2 b\n"
			    + ") \n"
			    + "select \n"
			    + "    a as alias_a, \n"
			    + "    b as alias_b, \n"
			    + "    (select c from schema_e.table_sel1) as alias_c \n"
			    + "from schema_a.table_sel2 ta \n"
			    + "join schema_b.table_sel3 tb using(c)\n"
			    + "join ws1 using(c)"
			    + "where ta.field = @var1;\n"
			    + "select * from table_sel4;\n"
			    + "create table table_cr1 (field1 varchar, field2 varchar) engine InnoDB;"
			    + "create table table_cr2 (field1 varchar, field2 varchar) engine InnoDB;\n";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		assertEquals("input", 6, p.getAbsoluteTablesRead().size());
		for (String t : p.getAbsoluteTablesWritten()) {
			System.out.println(t);
		}
		assertEquals("output", 2, p.getAbsoluteTablesWritten().size());
		assertEquals("create", 2, p.getAbsoluteTablesCreated().size());
	}

	@Test
	public void testLongSQL() throws Exception {
		String sql1 = "CREATE TABLE Report.Customer_Service_Report_1_cw AS ( \n"
				+ "SELECT \n"
				+ "	YEAR(MAX(DATE_ADD(CURRENT_DATE, INTERVAL - WEEKDAY(CURRENT_DATE) - 1 DAY)))     as cyearMax, \n"
				+ "	YEAR(MIN(DATE_ADD(CURRENT_DATE, INTERVAL - WEEKDAY(CURRENT_DATE) - 1 DAY)))     as cyearMin, \n"
				+ "	WEEK(MAX(DATE_ADD(CURRENT_DATE, INTERVAL - WEEKDAY(CURRENT_DATE) - 1 DAY)), 3)  as cwMax, \n"
				+ "	CURRENT_DATE                                                                    as last_update, \n"
				+ "	base.cyear, \n"
				+ "	CASE \n"
				+ "    WHEN  \n"
				+ "      (base.cyear NOT IN (2016, 2020, 2024) AND base.cw = 53) \n"
				+ "      OR (MONTH(base.cw_dtMin) = 1 AND base.cw > 51) \n"
				+ "    THEN 0  \n"
				+ "    ELSE base.cw \n"
				+ "  END AS cw, \n"
				+ "	base.cw_dtMin, \n"
				+ "	base.brand, \n"
				+ "	base.brand_type, \n"
				+ "	base.ticket_type, \n"
				+ "	IF(base.type_total = '', 'not_in_type_total', base.type_total) type_total, \n"
				+ "	base.channel, \n"
				+ "	base.`28491752_value` as tool, \n"
				+ "	base.satisfaction_rating, \n"
				+ "	IFNULL(data.tickets, 0) tickets, \n"
				+ "	data.min_first_reply, \n"
				+ "	data.min_resolution \n"
				+ "/* \n"
				+ "################################ \n"
				+ "# BASE: all Dimensions each Week (ensures that there are no missing values in tableau) \n"
				+ "################################ \n"
				+ "*/ \n"
				+ "FROM ( \n"
				+ "        SELECT \n"
				+ "        dts.cyear, \n"
				+ "        dts.cw, \n"
				+ "        dts.cw_dtMin, \n"
				+ "        dim.brand, \n"
				+ "        dim.brand_type, \n"
				+ "        dim.ticket_type, \n"
				+ "        dim.type_total, \n"
				+ "        dim.channel, \n"
				+ "        dim.`28491752_value`, \n"
				+ "        dim.satisfaction_rating \n"
				+ " \n"
				+ "        FROM (SELECT  \n"
				+ "                -- `date`                                                                          as dt, \n"
				+ "                WEEK(`date`, 3)                                                                 as cw, \n"
				+ "                YEAR(`date`)                                                                    as cyear, \n"
				+ "                DATE(MAX(`date`))     as cw_dtMax, \n"
				+ "                DATE(MIN(`date`))     as cw_dtMin \n"
				+ "                         \n"
				+ "              from ARBEIT.DIM_DATE  \n"
				+ "              WHERE `date` >= '2020-01-01'  \n"
				+ "                and `date` <= DATE_ADD(CURRENT_DATE, INTERVAL - WEEKDAY(CURRENT_DATE) - 1 DAY) \n"
				+ "              GROUP BY 1, 2 \n"
				+ "        ) dts \n"
				+ " \n"
				+ "        CROSS JOIN ( \n"
				+ "        SELECT \n"
				+ "                  src.brand, \n"
				+ "                  IF(src.brand = 'Admin Support (intern)'  \n"
				+ "                      AND src.`360006503440_id` IS NOT NULL \n"
				+ "                      AND `SYSTEM` = 0 \n"
				+ "                      AND ABANDONED = 0, \"ka\", \"not_ka\") as brand_type,  \n"
				+ "                      IFNULL( \n"
				+ "                          (CASE  \n"
				+ "                              WHEN src.brand like 'Support %' or src.brand = 'Kyto' THEN  \n"
				+ "                                  (CASE \n"
				+ "                                    WHEN src.`25180779_id` = 28636729 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Registration/Account' \n"
				+ "                                    WHEN src.`25180779_id` = 28636739 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'My Order' \n"
				+ "                                    WHEN src.`25180779_id` = 28636769 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Delivery and shipping conditions' \n"
				+ "                                    WHEN src.`25180779_id` = 29236425 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Other' \n"
				+ "                                    WHEN src.`25180779_id` = 29526209 AND SALES = 0 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 1 THEN 'Feedback' \n"
				+ "                                    WHEN src.`25180779_id` = 29635975 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product' \n"
				+ "                                    WHEN src.`25180779_id` = 360000229869 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product from other merchant' \n"
				+ "                                    WHEN src.`25180779_id` = 38679545 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Payment/Invoice' \n"
				+ "                                    WHEN src.`25180779_id` = 38679565 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Order cancellation' \n"
				+ "                                    WHEN src.`25180779_id` = 38679605 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Incident' \n"
				+ "                                    WHEN src.`25180779_id` = 40983905 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product claim' \n"
				+ "                                    WHEN src.`25180779_id` IS NULL AND src.`360006503440_id` IS NULL AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Empty' \n"
				+ "                                    ELSE 'not_in_by_brand' \n"
				+ "                                  END) \n"
				+ "                              WHEN src.brand = 'Admin Support (intern)' AND src.`360006503440_id` IS NULL THEN \n"
				+ "                                  (CASE  \n"
				+ "                                    -- Admin Support (intern) - not KA \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758519 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging�orders' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758539 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging�contracts'  \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758559 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging Quote�requests' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758579 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Login' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758599 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Registration' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758619 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Products Onlineshop' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758639 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Quote' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758659 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Orderoverview' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758679 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Contractportal' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758699 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'KSC' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758719 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Marketplace' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758739 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Other Errors in Shop' \n"
				+ "                                    WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` IS NULL AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Empty'  \n"
				+ "                                    ELSE 'not_in_by_brand' \n"
				+ "                                   END) \n"
				+ "                              WHEN src.brand = 'Admin Support (intern)' AND src.`360006503440_id` IS NOT NULL THEN     \n"
				+ "                                   (CASE \n"
				+ "                                   -- Admin Support (intern) - KA \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006842880, 360014238659) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Issue with customer configuration in KA' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006842900, 360014238679) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Problem with PDF extraction' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006842920, 360014238699) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'DocParser' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006842940, 360014238719) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Wrong handling of KA' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006842960, 360014238759) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Feedback KA' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360006503440, 360014238739) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Bug ERP' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360014219399)               AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Bug KA' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360013353300)               AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Match' \n"
				+ "                                    WHEN src.`360006503440_id` IN (1900002398094)              AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'IEPO' \n"
				+ "                                    WHEN src.`360006503440_id` IN (5205486064402)              AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Offboarding employee' \n"
				+ "                                    WHEN src.`360006503440_id` IN (10190157790354)             AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'DnD' \n"
				+ "                                    WHEN src.`360006503440_id` IN (360009439140, 360014238779) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Other KA'                 \n"
				+ "                                    ELSE 'not_in_by_brand' \n"
				+ "                                    END) \n"
				+ "                            END), 'not_in_by_brand') AS ticket_type, \n"
				+ "                            src.type_total, \n"
				+ "                            src.channel, \n"
				+ "                            src.`28491752_value`, -- tool \n"
				+ "                            src.satisfaction_rating \n"
				+ "              FROM       \n"
				+ "                  Report.Customer_Service_Report_0_base AS src \n"
				+ "              -- WHERE src.brand LIKE 'Support %' or src.brand = 'Kyto' or src.brand = 'Admin Support (intern)' \n"
				+ "                   \n"
				+ "              GROUP BY  \n"
				+ "                   \n"
				+ "                  src.brand,  \n"
				+ "                  ticket_type, \n"
				+ "                  brand_type, \n"
				+ "                  src.type_total, \n"
				+ "                  src.channel, \n"
				+ "                  src.`28491752_value`, -- tool \n"
				+ "                  src.satisfaction_rating \n"
				+ "                   \n"
				+ "               -- HAVING ticket_type IS NOT NULL \n"
				+ "        ) dim \n"
				+ "      GROUP BY 1, 2, 3, 4, 5, 6, 7, 8, 9, 10  \n"
				+ ") base \n"
				+ "/* \n"
				+ "################################ \n"
				+ "# DATA: actual data \n"
				+ "################################ \n"
				+ "*/ \n"
				+ "LEFT JOIN ( \n"
				+ "      SELECT \n"
				+ "          src.cwMax, \n"
				+ "          src.cyearMax, \n"
				+ "          src.cw_start_solved, \n"
				+ "          src.cw_solved, \n"
				+ "          src.cyear_solved, \n"
				+ "          src.brand, \n"
				+ "          IF(src.brand = 'Admin Support (intern)'  \n"
				+ "              AND src.`360006503440_id` IS NOT NULL \n"
				+ "              AND `SYSTEM` = 0 \n"
				+ "              AND ABANDONED = 0, \"ka\", \"not_ka\") as brand_type,  \n"
				+ "          IFNULL( \n"
				+ "              (CASE  \n"
				+ "                  WHEN src.brand like 'Support %' or src.brand = 'Kyto' THEN  \n"
				+ "                      (CASE \n"
				+ "                        WHEN src.`25180779_id` = 28636729 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Registration/Account' \n"
				+ "                        WHEN src.`25180779_id` = 28636739 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'My Order' \n"
				+ "                        WHEN src.`25180779_id` = 28636769 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Delivery and shipping conditions' \n"
				+ "                        WHEN src.`25180779_id` = 29236425 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Other' \n"
				+ "                        WHEN src.`25180779_id` = 29526209 AND SALES = 0 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 1 THEN 'Feedback' \n"
				+ "                        WHEN src.`25180779_id` = 29635975 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product' \n"
				+ "                        WHEN src.`25180779_id` = 360000229869 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product from other merchant' \n"
				+ "                        WHEN src.`25180779_id` = 38679545 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Payment/Invoice' \n"
				+ "                        WHEN src.`25180779_id` = 38679565 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Order cancellation' \n"
				+ "                        WHEN src.`25180779_id` = 38679605 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Incident' \n"
				+ "                        WHEN src.`25180779_id` = 40983905 AND SALES = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND TECHNICAL = 0 THEN 'Product claim' \n"
				+ "                        WHEN src.`25180779_id` IS NULL AND src.`360006503440_id` IS NULL AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Empty' \n"
				+ "                        ELSE \"not_in_by_brand\" \n"
				+ "                      END) \n"
				+ "                  WHEN src.brand = 'Admin Support (intern)' AND src.`360006503440_id` IS NULL THEN \n"
				+ "                      (CASE  \n"
				+ "                        -- Admin Support (intern) - not KA \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758519 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging�orders' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758539 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging�contracts'  \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758559 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Hanging Quote�requests' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758579 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Login' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758599 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Registration' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758619 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Products Onlineshop' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758639 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Quote' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758659 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Orderoverview' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758679 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Contractportal' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758699 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'KSC' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758719 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Marketplace' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` = 360020758739 AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Other Errors in Shop' \n"
				+ "                        WHEN src.`360006503440_id` IS NULL AND src.`360016102099_id` IS NULL AND TECHNICAL = 1 AND `SYSTEM` = 0 AND ABANDONED = 0 AND SALES = 0 THEN 'Empty'  \n"
				+ "                        ELSE \"not_in_by_brand\" \n"
				+ "                       END) \n"
				+ "                  WHEN src.brand = 'Admin Support (intern)' AND src.`360006503440_id` IS NOT NULL THEN     \n"
				+ "                       (CASE \n"
				+ "                       -- Admin Support (intern) - KA \n"
				+ "                        WHEN src.`360006503440_id` IN (360006842880, 360014238659) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Issue with customer configuration in KA' \n"
				+ "                        WHEN src.`360006503440_id` IN (360006842900, 360014238679) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Problem with PDF extraction' \n"
				+ "                        WHEN src.`360006503440_id` IN (360006842920, 360014238699) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'DocParser' \n"
				+ "                        WHEN src.`360006503440_id` IN (360006842940, 360014238719) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Wrong handling of KA' \n"
				+ "                        WHEN src.`360006503440_id` IN (360006842960, 360014238759) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Feedback KA' \n"
				+ "                        WHEN src.`360006503440_id` IN (360006503440, 360014238739) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Bug ERP' \n"
				+ "                        WHEN src.`360006503440_id` IN (360014219399)               AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Bug KA' \n"
				+ "                        WHEN src.`360006503440_id` IN (360013353300)               AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Match' \n"
				+ "                        WHEN src.`360006503440_id` IN (1900002398094)              AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'IEPO' \n"
				+ "                        WHEN src.`360006503440_id` IN (5205486064402)              AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Offboarding employee' \n"
				+ "                        WHEN src.`360006503440_id` IN (10190157790354)             AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'DnD' \n"
				+ "                        WHEN src.`360006503440_id` IN (360009439140, 360014238779) AND `SYSTEM` = 0 AND ABANDONED = 0 THEN 'Other KA'                 \n"
				+ "                        ELSE \"not_in_by_brand\" \n"
				+ "                        END) \n"
				+ "                END), 'not_in_by_brand') AS ticket_type, \n"
				+ "            src.type_total, \n"
				+ "            src.channel, \n"
				+ "            src.`28491752_value`, -- tool \n"
				+ "            src.satisfaction_rating, \n"
				+ "            COUNT(src.id) tickets, \n"
				+ "            SUM(src.reply_time_in_minutes_business) min_first_reply, \n"
				+ "            SUM(src.first_resolution_time_in_minutes_business) min_resolution \n"
				+ "      FROM       \n"
				+ "          Report.Customer_Service_Report_0_base AS src \n"
				+ "      -- WHERE src.brand LIKE 'Support %' or src.brand = 'Kyto' or src.brand = 'Admin Support (intern)' \n"
				+ "          -- src.brand != 'Admin Support (intern)' \n"
				+ "          -- AND src.brand LIKE 'Support %' or src.brand = 'Kyto' or src.brand = 'Admin Support (intern)' \n"
				+ "          -- AND src.`360006503440_id` IS NULL -- sonst werden auch KA-Themen in Admin Support (intern) mitegez�hlt unter Empty \n"
				+ "      GROUP BY  \n"
				+ "          src.cwMax, \n"
				+ "          src.cyearMax, \n"
				+ "          src.cw_start_solved, \n"
				+ "          src.cw_solved, \n"
				+ "          src.cyear_solved, \n"
				+ "          src.brand,  \n"
				+ "          ticket_type, \n"
				+ "          src.type_total, \n"
				+ "          src.channel, \n"
				+ "          src.`28491752_value`, -- tool \n"
				+ "          src.satisfaction_rating, \n"
				+ "          brand_type \n"
				+ "           \n"
				+ "       -- HAVING ticket_type IS NOT NULL \n"
				+ ") data \n"
				+ "ON base.cyear                   = data.cyear_solved  \n"
				+ "  AND base.cw                   = data.cw_solved  \n"
				+ "  AND base.brand                = data.brand  \n"
				+ "  AND base.brand_type           = data.brand_type \n"
				+ "  AND base.ticket_type          = data.ticket_type \n"
				+ "  AND base.type_total           = data.type_total \n"
				+ "  AND base.channel              = data.channel \n"
				+ "  AND base.`28491752_value`       = data.`28491752_value` -- tool \n"
				+ "  AND base.satisfaction_rating  = data.satisfaction_rating \n"
				+ "  \n"
				+ "GROUP BY  \n"
				+ "  base.cyear, \n"
				+ "  base.cw, \n"
				+ "  base.cw_dtMin, \n"
				+ "  base.brand, \n"
				+ "  base.brand_type, \n"
				+ "  base.ticket_type, \n"
				+ "  base.type_total, \n"
				+ "  base.channel, \n"
				+ "  base.`28491752_value`, -- tool \n"
				+ "  base.satisfaction_rating, \n"
				+ "  data.tickets, \n"
				+ "  data.min_first_reply, \n"
				+ "  data.min_resolution \n"
				+ ")";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		p.setTimeout(2000l);
		for (String t : p.getAbsoluteTablesRead()) {
			System.out.println(t);
		}
		assertEquals("input", 2, p.getAbsoluteTablesRead().size());
		assertEquals("create", 1, p.getAbsoluteTablesCreated().size());
	}

	@Test
	public void testCreateStrict() throws Exception {
		String sql1 = "create table table_cr1 (field1 varchar, field2 varchar) engine InnoDB;\n"
				+ "create table table_cr2 (field1 varchar, field2 varchar) engine InnoDB;";
		List<Statement> list = CCJSqlParserUtil.parseStatements(sql1);
		int count = 0;
		for (Statement stmt : list) {
			System.out.println(stmt.toString());
			System.out.println("========================");
			TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
			tablesNamesFinder.analyse(stmt);
			List<String> tableListCreate = tablesNamesFinder.getListTableNamesCreate();
			for (String t : tableListCreate) {
				System.out.println(t);
			}
			count = count + tableListCreate.size();
			assertEquals("create", 1, tableListCreate.size());
		}
		assertEquals("create total", 2, count);
	}

	@Test
	public void testSetStrict() throws Exception {
		String sql1 = "SET @to_date := CURRENT_DATE() - INTERVAL 1 DAY";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		String log = p.getParserErrorLog();
		if (log != null) {
			System.out.println(log);
		}
		assertTrue(log == null);
	}

	@Test
	public void testSelectsStrictOracle0() throws Exception {
		String sql1 = "with ws1 as (\n"
				    + "    select schema_c.function1(x) as alias_x from schema_c.table_c\n"
				    + "), \n"
				    + "ws2 as (\n"
				    + "    select y from schema_d.table_d\n"
				    + ") \n"
				    + "select \n"
				    + "    a as alias_a, \n"
				    + "    b as alias_b, \n"
				    + "    (select c from schema_e.table_e) as alias_c \n"
				    + "from schema_a.table_1 ta,table_b tb, table_d td \n"
				    + "where ta.x = tb.y and ta.b = :var1";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 6, tableList.size());
		List<String> functionNames = tablesNamesFinder.getListFunctionSignatures();
		for (String f : functionNames) {
			System.out.println(f);
		}
		assertEquals("wrong number of functions", 1, functionNames.size());
	}

	@Test
	public void testSelectProc0() throws Exception {
		String sql1 = "select a from procedureCall(1,2)";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> functionNames = tablesNamesFinder.getListFunctionSignatures();
		for (String f : functionNames) {
			System.out.println(f);
		}
		assertEquals("wrong number of functions", 1, functionNames.size());
	}

	@Test
	public void testTruncateTable0() throws Exception {
		String sql1 = "truncate table schema_a.table_a";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesOutput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 1, tableList.size());
	}

	@Test
	public void testDeleteTable0() throws Exception {
		String sql1 = "delete from schema_a.table_a a";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesOutput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 1, tableList.size());
	}

	@Test
	public void testUpdateTable0() throws Exception {
		String sql1 = "update schema_a.table_a a set x = b.v from schema_a.table_b b";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesOutput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 2, tableList.size());
	}
	
	@Test
	public void testDummySelect0() throws Exception {
		String sql1 = "select current_timestamp";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 0, tableList.size());
	}
	
	@Test
	public void testCreateTableFromSelect0() throws Exception {
		String sql1 = "create table schema_a.table_target as select f1,f2 from schema_a.table_source";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesCreate();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
		tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}
	
	@Test
	public void testCreateView0() throws Exception {
		String sql1 = "create view schema_a.view_target as (select f1,f2 from schema_a.table_source)";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesCreate();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
		tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}

	@Test
	public void testCreateViewWithJoin0() throws Exception {
		String sql1 = "create view schema_a.view_target as (select a.f1,b.f2 from schema_a.table_source1 a inner join schema_a.table_source2 b on a.f1 = b.f1)";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesCreate();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals(1, tableList.size());
		tableList = tablesNamesFinder.getListTableNamesInput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 2, tableList.size());
	}

	@Test
	public void testInsertWithVars0() throws Exception {
		String sql1 = "INSERT INTO Report.BENELUX_SEGMENT_KPI_CALC_VERSIONS\n"
				+ "(kpi_name, comment)\n"
				+ "values ('STOCK_ORDERS', @comment_ext);";
		Statement stmt = CCJSqlParserUtil.parse(sql1);
		TableAndProcedureNameFinder tablesNamesFinder = new TableAndProcedureNameFinder();
		tablesNamesFinder.analyse(stmt);
		List<String> tableList = tablesNamesFinder.getListTableNamesOutput();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 1, tableList.size());
	}

	@Test
	public void testInsertIntervalAndAt() throws Exception {
		String sql1 = "CREATE TEMPORARY TABLE IF NOT EXISTS order_history_init\n" + 
					"(KEY join2(CUSTOMER, DOC_NUMBER)) as \n" +
					"SELECT \n" +
					"    c.CUSTOMER, \n" +
					"    o.DOC_NUMBER,  \n" +
					"    COUNT(*) AS line_cou\n" + 
					"FROM \n" +
					"    Report.BNLX_EARLY_WARNING_CUST_SCOPE_TMP AS c \n" +
					"    INNER JOIN ARBEIT.SAP_ORDERS AS o \n" +
					"        ON c.CUSTOMER = o.CUSTOMER \n" +
					"WHERE \n" +
					"    o.CREATED_ON BETWEEN c.last_order_date - INTERVAL @history_days DAY AND c.last_order_date \n" +
					"    AND o.DOC_NUMBER IS NOT NULL \n" +
					"GROUP BY 1, 2;";
		StrictSQLParser parser = new StrictSQLParser();
		parser.parseStatementFromCode(sql1);
		List<String> tableList = parser.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 2, tableList.size());
		tableList = parser.getAbsoluteTablesCreated();
		assertEquals("wrong number of create tables", 0, tableList.size());
	}

	@Test
	public void testSelectWithInto() throws Exception {
		String sql1 = "SELECT MAX(id) FROM Report.BENELUX_SEGMENT_KPI_CALC_VERSIONS WHERE kpi_name='STOCK_ORDERS' INTO @ver_1;";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}

	@Test
	public void testSelectEnquotedFields() throws Exception {
		String sql1 = "SELECT 1234_a FROM Report.BENELUX_SEGMENT_KPI_CALC_VERSIONS";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}

	@Test
	public void testSelectWithCase() throws Exception {
		String sql1 = "SELECT\n case when f1 > 0 then 1 else 0 end as field1,\n field2 \nFROM Report.BENELUX_SEGMENT_KPI_CALC_VERSIONS";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}

	@Test
	public void testInsertIgnore() throws Exception {
		String sql1 = "insert ignore into ins_table (f1,f2) values('1','2')";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesWritten();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 1, tableList.size());
	}

	@Test
	public void testInsertOnConflict() throws Exception {
		String sql1 = "INSERT INTO t1 (a,b,c) VALUES (1,2,3),(4,5,6) ON DUPLICATE KEY UPDATE c=VALUES(a)+VALUES(b)";
		StrictSQLParser p = new StrictSQLParser();
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesWritten();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of written tables", 1, tableList.size());
	}
	
	@Test
	public void testAnalyseView() throws Exception {
		String sql = "create or replace\n"
				+ "view ARBEIT.DIM_DATE as\n"
				+ "select\n"
				+ "	`monitor`.`datalab_calendar`.`DATE_AS_INT` AS `DATE_AS_INT`,\n"
				+ "	`monitor`.`datalab_calendar`.`DATE_AS_DATE` AS `date`,\n"
				+ "	`monitor`.`datalab_calendar`.`DAY_OF_YEAR_AS_INT` AS `day_of_year`,\n"
				+ "	`monitor`.`datalab_calendar`.`DAY_OF_WEEK_AS_INT` AS `day_of_week`,\n"
				+ "	(case\n"
				+ "		when (`monitor`.`datalab_calendar`.`DAY_OF_WEEK_AS_INT` > 5) then 1\n"
				+ "		else 0\n"
				+ "	end) AS `weekend`,\n"
				+ "	`monitor`.`datalab_calendar`.`WEEK_DAY_NAME` AS `dayname`,\n"
				+ "	`monitor`.`datalab_calendar`.`WEEK_DAY_SHORT_NAME` AS `dayname_s`,\n"
				+ "	`monitor`.`datalab_calendar`.`WEEK_AS_INT` AS `week_of_year`,\n"
				+ "	(case\n"
				+ "		when (`monitor`.`datalab_calendar`.`WEEK_AS_INT` < 10) then concat(`monitor`.`datalab_calendar`.`CAL_YEAR_AS_INT`, '_', '0', `monitor`.`datalab_calendar`.`WEEK_AS_INT`)\n"
				+ "		else concat(`monitor`.`datalab_calendar`.`CAL_YEAR_AS_INT`, '_', `monitor`.`datalab_calendar`.`WEEK_AS_INT`)\n"
				+ "	end) AS `year_week`,\n"
				+ "	`monitor`.`datalab_calendar`.`WEEK_START_DATE` AS `WEEK_START_DATE`,\n"
				+ "	`monitor`.`datalab_calendar`.`WEEK_END_DATE` AS `WEEK_END_DATE`,\n"
				+ "	(`monitor`.`datalab_calendar`.`WEEK_END_DATE` + interval -(1) day) AS `WEEK_LAST_DATE`,\n"
				+ "	`monitor`.`datalab_calendar`.`YEAR_OF_WEEK_AS_INT` AS `YEAR_OF_WEEK_AS_INT`,\n"
				+ "	`monitor`.`datalab_calendar`.`DAY_OF_MONTH_AS_INT` AS `day_of_month`,\n"
				+ "	`monitor`.`datalab_calendar`.`MONTH_AS_INT` AS `MONTH_AS_INT`,\n"
				+ "	(case\n"
				+ "		when (`monitor`.`datalab_calendar`.`MONTH_AS_INT` < 10) then concat('0', `monitor`.`datalab_calendar`.`MONTH_AS_INT`)\n"
				+ "		else `monitor`.`datalab_calendar`.`MONTH_AS_INT`\n"
				+ "	end) AS `month`,\n"
				+ "	(case\n"
				+ "		when (`monitor`.`datalab_calendar`.`MONTH_AS_INT` < 10) then concat(`monitor`.`datalab_calendar`.`CAL_YEAR_AS_INT`, '_', '0', `monitor`.`datalab_calendar`.`MONTH_AS_INT`)\n"
				+ "		else concat(`monitor`.`datalab_calendar`.`CAL_YEAR_AS_INT`, '_', `monitor`.`datalab_calendar`.`MONTH_AS_INT`)\n"
				+ "	end) AS `year_month`,\n"
				+ "	`monitor`.`datalab_calendar`.`MONTH_NAME` AS `monthname`,\n"
				+ "	`monitor`.`datalab_calendar`.`MONTH_SHORT_NAME` AS `monthname_s`,\n"
				+ "	`monitor`.`datalab_calendar`.`MONTH_START_DATE` AS `MONTH_START_DATE`,\n"
				+ "	`monitor`.`datalab_calendar`.`MONTH_END_DATE` AS `MONTH_END_DATE`,\n"
				+ "	`monitor`.`datalab_calendar`.`QUARTER_AS_INT` AS `quarter`,\n"
				+ "	`monitor`.`datalab_calendar`.`CAL_YEAR_AS_INT` AS `year`,\n"
				+ "	`monitor`.`datalab_calendar`.`FIN_YEAR_AS_INT` AS `FIN_YEAR_AS_INT`,\n"
				+ "	`monitor`.`datalab_calendar`.`FIN_MONTH_AS_INT` AS `FIN_MONTH_AS_INT`,\n"
				+ "	`monitor`.`datalab_calendar`.`FIN_QUARTER_AS_INT` AS `FIN_QUARTER_AS_INT`,\n"
				+ "	`monitor`.`datalab_calendar`.`UTC_MILLISECONDS` AS `UTC_MILLISECONDS`,\n"
				+ "	`monitor`.`datalab_calendar`.`IS_LAST_DAY_OF_MONTH` AS `IS_LAST_DAY_OF_MONTH`\n"
				+ "from\n"
				+ "	`monitor`.`datalab_calendar`";
		StrictSQLParser p = new StrictSQLParser();
		p.setTimeout(100000l);	
		p.parseScriptFromCode(sql);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}
	
	@Test
	public void testAnalyseView2() throws Exception {
		String sql = "CREATE OR REPLACE\n"
				+ "ALGORITHM = UNDEFINED VIEW `Report`.`vLogisticVehiclePosition` AS\n"
				+ "select\n"
				+ "    `Report`.`LogisticVehiclePosition`.`SITE` AS `SITE`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`TKNUM` AS `TKNUM`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`DPTBG` AS `DPTBG`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`TRUCK_ID` AS `TRUCK_ID`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`TIMESTAMP` AS `TIMESTAMP`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`LONGITUDE` AS `LONGITUDE`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`LATITUDE` AS `LATITUDE`,\n"
				+ "    `Report`.`LogisticVehiclePosition`.`EVENT_ID` AS `EVENT_ID`\n"
				+ "    ,row_number() OVER (PARTITION BY `Report`.`LogisticVehiclePosition`.`TKNUM` "
				+ "ORDER BY "
				+ "    `Report`.`LogisticVehiclePosition`.`UTC_TIMESTAMP` ) AS `DRIVE_ORDER`\n"
				+ "    ,cast(NULL as char(30) charset utf8mb3) AS `CUSTOMER_NAME`\n"
				+ "from\n"
				+ "    `Report`.`LogisticVehiclePosition`;";
		StrictSQLParser p = new StrictSQLParser();
		p.setThrowExeptionInsteadOfErrorText(true);
		p.setTimeout(100000l);	
		p.parseScriptFromCode(sql);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
		tableList = p.getAbsoluteTablesCreated();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of created tables", 1, tableList.size());
	}

	@Test
	public void testAnalyseView3() throws Exception {
		String sql = "create or replace\n"
				+ "view Logistics.vTransportData as\n"
				+ "select\n"
				+ "	`vttk`.`TKNUM` AS `VttkTknum`,\n"
				+ "	`yt14`.`TKNUM` AS `Yt14Tknum`,\n"
				+ "	`yt13`.`TKNUM` AS `yt13Tknum`,\n"
				+ "	year(`vttk`.`DPTBG`) AS `YearDptbg`,\n"
				+ "	month(`vttk`.`DPTBG`) AS `MonthDptbg`,\n"
				+ "	dayofmonth(`vttk`.`DPTBG`) AS `DayDptbg`,\n"
				+ "	(weekday(`vttk`.`DPTBG`) + 1) AS `Weekday`,\n"
				+ "	left(`vttk`.`TPLST`,\n"
				+ "	2) AS `CountrySalesorg`,\n"
				+ "	`vttk`.`TPLST` AS `TPLST`,\n"
				+ "	`yt14`.`PG_ID` AS `PG_ID`,\n"
				+ "	`yt14`.`DEPOT` AS `DEPOT`,\n"
				+ "	`vttk`.`ERDAT` AS `VttkErdat`,\n"
				+ "	`vttk`.`ERZET` AS `VttkErzet`,\n"
				+ "	`vttk`.`AEDAT` AS `VttkAedat`,\n"
				+ "	`vttk`.`AEZET` AS `VttkAezet`,\n"
				+ "	`yt14`.`ERDAT` AS `Yt14Erdat`,\n"
				+ "	`yt14`.`ERZET` AS `Yt14Erzet`,\n"
				+ "	`yt14`.`AEDAT` AS `Yt14Aedat`,\n"
				+ "	`yt14`.`AEZET` AS `Yt14Aezet`,\n"
				+ "	`vttk`.`SHTYP` AS `SHTYP`,\n"
				+ "	`vttk`.`TPBEZ` AS `TPBEZ`,\n"
				+ "	`vttk`.`SIGNI` AS `SIGNI`,\n"
				+ "	`vttk`.`EXTI1` AS `EXTI1`,\n"
				+ "	`vttk`.`EXTI2` AS `EXTI2`,\n"
				+ "	`vttk`.`ADD01` AS `ADD01`,\n"
				+ "	`vttk`.`ADD02` AS `ADD02`,\n"
				+ "	`vttk`.`ADD03` AS `ADD03`,\n"
				+ "	`vttk`.`ADD04` AS `ADD04`,\n"
				+ "	`vttk`.`TEXT1` AS `TEXT1`,\n"
				+ "	`vttk`.`TEXT2` AS `TEXT2`,\n"
				+ "	`vttk`.`TEXT3` AS `TEXT3`,\n"
				+ "	`vttk`.`TEXT4` AS `TEXT4`,\n"
				+ "	(case\n"
				+ "		when (coalesce(`yt14`.`YY_PAYLOAD`, 0) = 0) then `vttk`.`ALLOWED_TWGT`\n"
				+ "		else `yt14`.`YY_PAYLOAD`\n"
				+ "	end) AS `Payload`,\n"
				+ "	`yt14`.`RETURN_TO_HUB_YN` AS `RETURN_TO_HUB_YN`,\n"
				+ "	`yt14`.`YY_TOUR_REV` AS `YY_TOUR_REV`,\n"
				+ "	`yt14`.`PLART` AS `PLART`,\n"
				+ "	`yt14`.`DRIVING_PROFILE` AS `DRIVING_PROFILE`,\n"
				+ "	(case\n"
				+ "		when (coalesce(`vttk`.`YY_GROSS_WEIGHT`, 0) = 0) then (case\n"
				+ "			when (coalesce(`vttk`.`YY_TOT_WEIGHT`, 0) = 0) then (case\n"
				+ "				when (coalesce(`vttk`.`YY_TWGTA`, 0) = 0) then `yt13Tp1`.`GEWICHT_DECR`\n"
				+ "				else `vttk`.`YY_TWGTA`\n"
				+ "			end)\n"
				+ "			else `vttk`.`YY_TOT_WEIGHT`\n"
				+ "		end)\n"
				+ "		else `vttk`.`YY_GROSS_WEIGHT`\n"
				+ "	end) AS `TotalLoadWeight`,\n"
				+ "	(case\n"
				+ "		when (coalesce(`yt14`.`UTILIZATION`, 0) = 0) then `vttk`.`YY_CAP_UT_TRUCK`\n"
				+ "		else `yt14`.`UTILIZATION`\n"
				+ "	end) AS `CapacityUtilisation`,\n"
				+ "	(case\n"
				+ "		when (coalesce(`yt14`.`YY_GR_MARGIN_TOT`, 0) = 0) then `vttk`.`YY_GM_MAP`\n"
				+ "		else `yt14`.`YY_GR_MARGIN_TOT`\n"
				+ "	end) AS `GrossMargin`,\n"
				+ "	`vttk`.`TNDR_LDLG` AS `TNDR_LDLG`,\n"
				+ "	`vttk`.`TDLNR` AS `TDLNR`,\n"
				+ "	(case\n"
				+ "		when ((left(`vttk`.`TDLNR`,\n"
				+ "		2) = '08')\n"
				+ "		or (left(`vttk`.`TDLNR`,\n"
				+ "		1) = '8')) then 'Y'\n"
				+ "		else 'N'\n"
				+ "	end) AS `OwnFleet`,\n"
				+ "	`vttk`.`DPTBG` AS `DPTBG`,\n"
				+ "	`vttk`.`UPTBG` AS `UPTBG`,\n"
				+ "	`yt14`.`DATBG` AS `DATBG`,\n"
				+ "	`yt14`.`UATBG` AS `UATBG`,\n"
				+ "	`vttk`.`DPTEN` AS `DPTEN`,\n"
				+ "	`vttk`.`UPTEN` AS `UPTEN`,\n"
				+ "	`yt14`.`DATEN` AS `DATEN`,\n"
				+ "	`yt14`.`UATEN` AS `UATEN`,\n"
				+ "	((((`yt13MaxTpNum`.`DAUER` DIV 10000) * 3600) + (((`yt13MaxTpNum`.`DAUER` DIV 100) % 100) * 60)) + (`yt13MaxTpNum`.`DAUER` % 100)) AS `DAUER`,\n"
				+ "	((((`vttk`.`GESZTD` DIV 10000) * 3600) + (((`vttk`.`GESZTD` DIV 100) % 100) * 60)) + (`vttk`.`GESZTD` % 100)) AS `GESZTD`,\n"
				+ "	((((`yt14`.`GESZTDA` DIV 10000) * 3600) + (((`yt14`.`GESZTDA` DIV 100) % 100) * 60)) + (`yt14`.`GESZTDA` % 100)) AS `GESZTDA`,\n"
				+ "	((((`vttk`.`FAHZTD` DIV 10000) * 3600) + (((`vttk`.`FAHZTD` DIV 100) % 100) * 60)) + (`vttk`.`FAHZTD` % 100)) AS `FAHZTD`,\n"
				+ "	((((`yt14`.`FAHZTDA` DIV 10000) * 3600) + (((`yt14`.`FAHZTDA` DIV 100) % 100) * 60)) + (`yt14`.`FAHZTDA` % 100)) AS `FAHZTDA`,\n"
				+ "	((((`vttk`.`WARZTD` DIV 10000) * 3600) + (((`vttk`.`WARZTD` DIV 100) % 100) * 60)) + (`vttk`.`WARZTD` % 100)) AS `WARZTD`,\n"
				+ "	((((`yt14`.`WARZTDA` DIV 10000) * 3600) + (((`yt14`.`WARZTDA` DIV 100) % 100) * 60)) + (`yt14`.`WARZTDA` % 100)) AS `WARZTDA`,\n"
				+ "	`vttk`.`DISTZ` AS `DISTZ`,\n"
				+ "	`yt14`.`YY_DIST_TOT_ACT` AS `YY_DIST_TOT_ACT`,\n"
				+ "	`vttk`.`MEDST` AS `MEDST`,\n"
				+ "	`yt14`.`YY_PLAN_TOO_LONG` AS `YY_PLAN_TOO_LONG`,\n"
				+ "	`yt14`.`YY_DUR_TOO_LONG` AS `YY_DUR_TOO_LONG`,\n"
				+ "	`vtts`.`CntPlanedStops` AS `CntPlanedStops`,\n"
				+ "	`yt13Weight`.`CntVisitedStops` AS `CntVisitedStops`,\n"
				+ "	`yt13`.`AvgPlanedDropWeight` AS `AvgPlanedDropWeight`,\n"
				+ "	`yt13Weight`.`AvgActualDropWeight` AS `AvgActualDropWeight`,\n"
				+ "	`yt14`.`YY_STOP_CANCLD` AS `YY_STOP_CANCLD`,\n"
				+ "	`yt14`.`YY_ITEM_DEFIC` AS `YY_ITEM_DEFIC`,\n"
				+ "	(((hour(`yt13MaxTpNum`.`FAHRZ`) * 3600) + (minute(`yt13MaxTpNum`.`FAHRZ`) * 60)) + second(`yt13MaxTpNum`.`FAHRZ`)) AS `PlannedTimeBackDepot`,\n"
				+ "	((((((((`yt14`.`GESZTDA` DIV 10000) * 3600) + (((`yt14`.`GESZTDA` DIV 100) % 100) * 60)) + (`yt14`.`GESZTDA` % 100)) - ((`yt14`.`WARZTDA` DIV 10000) * 3600)) + (((`yt14`.`WARZTDA` DIV 100) % 100) * 60)) + (`yt14`.`WARZTDA` % 100)) - `yt13AllSum`.`SumFahztda`) AS `ActualTimeBackDepot`,\n"
				+ "	(case\n"
				+ "		when (coalesce(`yt13MaxTpNum`.`DISTANZ`, 0) = 0) then `yt13MaxTpNum`.`DISTANZ_MI`\n"
				+ "		else `yt13MaxTpNum`.`DISTANZ`\n"
				+ "	end) AS `PlannedDistanceBackDepot`,\n"
				+ "	(`yt14`.`YY_DIST_TOT_ACT` - `yt13AllSum`.`SumYyDistTpAct`) AS `ActualDistBackDepot`,\n"
				+ "	`yt13AllSum`.`FixTimeIncl` AS `FixTimeIncl`,\n"
				+ "	`yt13AllSum`.`PdfShare` AS `PdfShare`\n"
				+ "from\n"
				+ "	(((((((`Logistics`.`L_L_005_Load_VTTK` `vttk`\n"
				+ "left join `Logistics`.`L_L_010_Load_YKLLO_T_014` `yt14` on\n"
				+ "	(((`vttk`.`MANDT` = `yt14`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `yt14`.`TKNUM`)\n"
				+ "			and (`yt14`.`flag_active` = 1))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`Logistics`.`L_L_007_Load_VTTS`.`MANDT` AS `MANDT`,\n"
				+ "		`Logistics`.`L_L_007_Load_VTTS`.`TKNUM` AS `TKNUM`,\n"
				+ "		count(0) AS `CntPlanedStops`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_007_Load_VTTS`\n"
				+ "	group by\n"
				+ "		`Logistics`.`L_L_007_Load_VTTS`.`MANDT`,\n"
				+ "		`Logistics`.`L_L_007_Load_VTTS`.`TKNUM`) `vtts` on\n"
				+ "	(((`vttk`.`MANDT` = `vtts`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `vtts`.`TKNUM`))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		count(0) AS `CntVisitedStops`,\n"
				+ "		avg(`yt13`.`GEWICHT`) AS `AvgActualDropWeight`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	where\n"
				+ "		((`yt13`.`ID` < 1000)\n"
				+ "			and (`yt13`.`YY_TSNUM_ACT` > 0)\n"
				+ "				and (`yt13`.`flag_active` = 1))\n"
				+ "	group by\n"
				+ "		`yt13`.`MANDT`,\n"
				+ "		`yt13`.`TKNUM`) `yt13Weight` on\n"
				+ "	(((`vttk`.`MANDT` = `yt13Weight`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `yt13Weight`.`TKNUM`))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		avg(`yt13`.`GEWICHT`) AS `AvgPlanedDropWeight`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	where\n"
				+ "		((`yt13`.`ID` < 1000)\n"
				+ "			and (`yt13`.`flag_active` = 1))\n"
				+ "	group by\n"
				+ "		`yt13`.`MANDT`,\n"
				+ "		`yt13`.`TKNUM`) `yt13` on\n"
				+ "	(((`vttk`.`MANDT` = `yt13`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `yt13`.`TKNUM`))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		`yt13`.`GEWICHT_DECR` AS `GEWICHT_DECR`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	where\n"
				+ "		((`yt13`.`TPNUM` = 1)\n"
				+ "			and (`yt13`.`flag_active` = 1))) `yt13Tp1` on\n"
				+ "	(((`vttk`.`MANDT` = `yt13Tp1`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `yt13Tp1`.`TKNUM`))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		`yt13`.`DAUER` AS `DAUER`,\n"
				+ "		`yt13`.`FAHRZ` AS `FAHRZ`,\n"
				+ "		`yt13`.`DISTANZ` AS `DISTANZ`,\n"
				+ "		`yt13`.`DISTANZ_MI` AS `DISTANZ_MI`\n"
				+ "	from\n"
				+ "		(`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	join (\n"
				+ "		select\n"
				+ "			`yt13`.`MANDT` AS `MANDT`,\n"
				+ "			`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "			max(`yt13`.`TPNUM`) AS `TPNUM`\n"
				+ "		from\n"
				+ "			`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "		where\n"
				+ "			(`yt13`.`flag_active` = 1)\n"
				+ "		group by\n"
				+ "			`yt13`.`MANDT`,\n"
				+ "			`yt13`.`TKNUM`) `yt13_2` on\n"
				+ "		(((`yt13`.`MANDT` = `yt13_2`.`MANDT`)\n"
				+ "			and (`yt13`.`TKNUM` = `yt13_2`.`TKNUM`)\n"
				+ "				and (`yt13`.`TPNUM` = `yt13_2`.`TPNUM`))))\n"
				+ "	where\n"
				+ "		(`yt13`.`flag_active` = 1)) `yt13MaxTpNum` on\n"
				+ "	(((`vttk`.`MANDT` = `yt13MaxTpNum`.`MANDT`)\n"
				+ "		and (`vttk`.`TKNUM` = `yt13MaxTpNum`.`TKNUM`))))\n"
				+ "left join (\n"
				+ "	select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		sum(((((`yt13`.`FAHZTDA` DIV 10000) * 3600) + (((`yt13`.`FAHZTDA` DIV 100) % 100) * 60)) + (`yt13`.`FAHZTDA` % 100))) AS `SumFahztda`,\n"
				+ "		sum(`yt13`.`YY_DIST_TP_ACT`) AS `SumYyDistTpAct`,\n"
				+ "		max(`yt13`.`YY_FIX_TIME`) AS `FixTimeIncl`,\n"
				+ "		(sum((case when (`yt13`.`YY_PDF_OK` = 'X') then 1 else 0 end)) / sum((case when (`yt13`.`YY_TSNUM_ACT` > 0) then 1 else 0 end))) AS `PdfShare`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	where\n"
				+ "		(`yt13`.`flag_active` = 1)\n"
				+ "	group by\n"
				+ "		`yt13`.`MANDT`,\n"
				+ "		`yt13`.`TKNUM`) `yt13AllSum` on\n"
				+ "	(((`yt13AllSum`.`MANDT` = `vttk`.`MANDT`)\n"
				+ "		and (`yt13AllSum`.`TKNUM` = `vttk`.`TKNUM`))))\n"
				+ "where\n"
				+ "	((1 = 1)\n"
				+ "		and (`vttk`.`SHTYP` not in ('YK99', 'YC20')))\n"
				+ "";
		StrictSQLParser p = new StrictSQLParser();
		p.setThrowExeptionInsteadOfErrorText(false);
		p.setTimeout(100000l);	
		p.parseScriptFromCode(sql);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 4, tableList.size());
		tableList = p.getAbsoluteTablesCreated();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of created tables", 1, tableList.size());
	}

	@Test
	public void testAnalyseView4() throws Exception {
		String sql = "select\n"
				+ "		`yt13`.`MANDT` AS `MANDT`,\n"
				+ "		`yt13`.`TKNUM` AS `TKNUM`,\n"
				+ "		sum(((`yt13`.`FAHZTDA` / 10000) * 3600) + (((`yt13`.`FAHZTDA` / 100) % 100) * 60) + (`yt13`.`FAHZTDA` % 100)) AS `SumFahztda`,\n"
//				+ "     sum(((`yt13`.`FAHZTDA` / 10000) * 3600) + (((`yt13`.`FAHZTDA` / 100) % 100) * 60) + (`yt13`.`FAHZTDA` % 100)) AS `SumFahztda`,\n"
				+ "		sum(`yt13`.`YY_DIST_TP_ACT`) AS `SumYyDistTpAct`,\n"
				+ "		max(`yt13`.`YY_FIX_TIME`) AS `FixTimeIncl`,\n"
				+ "		sum((case when (`yt13`.`YY_PDF_OK` = 'X') then 1 else 0 end)) / sum((case when (`yt13`.`YY_TSNUM_ACT` > 0) then 1 else 0 end)) AS `PdfShare`\n"
				+ "	from\n"
				+ "		`Logistics`.`L_L_011_Load_YKLLO_T_013` `yt13`\n"
				+ "	where\n"
				+ "		(`yt13`.`flag_active` = 1)\n"
				+ "	group by\n"
				+ "		`yt13`.`MANDT`,\n"
				+ "		`yt13`.`TKNUM`"
		;
		StrictSQLParser p = new StrictSQLParser();
		p.setThrowExeptionInsteadOfErrorText(true);
		p.setTimeout(100000l);	
		p.parseScriptFromCode(sql);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
		tableList = p.getAbsoluteTablesCreated();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of created tables", 0, tableList.size());
	}
	
	@Test
	public void testSelectWithDoubleQuoteStrict() throws Exception {
		String sql1 = "/* ApplicationName=L_L_013_VehiclePosition_PARCON_DTGPS_PS.tMysqlTableTransfer_1 */\n"
				+ "SELECT \n"
				+ "    MANDT,\n"
				+ "    GUID,\n"
				+ "    UTC_TIMESTAMP,\n"
				+ "    CASE WHEN UTC_DATE IS NOT NULL AND UTC_DATE > '00000000' THEN to_date(UTC_DATE,'YYYYMMDD') ELSE NULL end AS UTC_DATE,\n"
				+ "    CASE WHEN UTC_TIME IS NOT NULL AND UTC_TIME > '000000' THEN to_time(UTC_TIME,'HHMISS') ELSE NULL end AS UTC_TIME,\n"
				+ "    SOURCE_APP,\n"
				+ "    SOURCE_DEVICE,\n"
				+ "    LONGITUDE,\n"
				+ "    LATITUDE,\n"
				+ "    ALTITUDE,\n"
				+ "    POS_TEXT,\n"
				+ "    SPEED,\n"
				+ "    COURSE,\n"
				+ "    NUMSAT,\n"
				+ "    ACCURACY,\n"
				+ "    RELATION_TYPE,\n"
				+ "    RELATION_KEY,\n"
				+ "    DRIVER,\n"
				+ "    REL_DRIVER,\n"
				+ "    TAG1,\n"
				+ "    TAG2\n"
				+ "FROM\n"
				+ "    SAPSR3.\"/PARCON/DTGPS_PS\"\n"
				+ "WHERE\n"
				+ "	UTC_TIMESTAMP > '20240419111542'";
		StrictSQLParser p = new StrictSQLParser();
		p.setThrowExeptionInsteadOfErrorText(true);
		p.setTimeout(100000l);	
		p.parseScriptFromCode(sql1);
		List<String> tableList = p.getAbsoluteTablesRead();
		for (String t : tableList) {
			System.out.println(t);
		}
		assertEquals("wrong number of read tables", 1, tableList.size());
	}


	@Test
	public void testNoThreadLeft() throws Exception {
		// every parse runs in an executor, its thread must end, otherwise a job analysing many queries never ends
		StrictSQLParser warmUp = new StrictSQLParser();
		warmUp.parseStatementFromCode("select a from t0");
		Thread.sleep(200);
		int before = Thread.activeCount();
		for (int i = 0; i < 20; i++) {
			StrictSQLParser p = new StrictSQLParser();
			p.parseStatementFromCode("insert into t" + i + " select a from s" + i);
		}
		Thread.sleep(500);
		int after = Thread.activeCount();
		assertTrue("threads before: " + before + " after: " + after, after <= before + 1);
	}

	private static StrictSQLParser parse(String script) throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseScriptFromCode(script);
		return p;
	}

	@Test
	public void testMerge() throws Exception {
		StrictSQLParser p = parse("merge into tgt t using src s on (t.id = s.id) when matched then update set t.v = s.v when not matched then insert (id, v) values (s.id, s.v)");
		assertEquals("[dflt.tgt]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.src]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testMergeUsingQuery() throws Exception {
		StrictSQLParser p = parse("merge into core.tgt t using (select a.id, b.v from s1 a join stage.s2 b on a.id = b.id) s on (t.id = s.id) when matched then update set t.v = s.v");
		assertEquals("[core.tgt]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.s1, stage.s2]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testReplaceAndUpsert() throws Exception {
		StrictSQLParser p = parse("replace into tgt (id) select id from src;\nupsert into tgt2 (id) values (1)");
		assertEquals("[dflt.tgt, dflt.tgt2]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.src]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testTemporaryTablesIgnored() throws Exception {
		StrictSQLParser p = parse("create temporary table TMP1 as select a from src1;\n"
				+ "insert into tmp1 select a from src2;\n"
				+ "insert into tgt select a from Tmp1;\n"
				+ "create view v1 as select a from tmp1");
		assertEquals("[dflt.src1, dflt.src2]", p.getAbsoluteTablesRead().toString());
		assertEquals("[dflt.tgt]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.v1]", p.getAbsoluteTablesCreated().toString());
	}

	@Test
	public void testFallbackKeepsSchemaAndTarget() throws Exception {
		StrictSQLParser p = parse("insert into tgt2 select a from src3 where a = %%% ");
		assertTrue(p.getParserErrorLog() != null);
		assertEquals("[dflt.src3]", p.getAbsoluteTablesRead().toString());
		assertEquals("[dflt.tgt2]", p.getAbsoluteTablesWritten().toString());
	}

	@Test
	public void testFallbackSelectForUpdateIsNoTarget() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.parseStatementFromCodeSimple("select a from src5 for update nowait");
		assertEquals("[src5]", p.getAbsoluteTablesRead().toString());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
	}

	@Test
	public void testAllStatementsOfOneCall() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.parseStatementFromCode("insert into t1 select a from s1; insert into t2 select a from s2");
		assertEquals("[t1, t2]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[s1, s2]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testAtSignFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.parseStatementFromCode("select a from s1 where b = @param");
		assertEquals("[s1]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testResetClearsErrors() throws Exception {
		StrictSQLParser p = parse("insert into tgt2 select a from src3 where a = %%% ");
		assertTrue(p.getParserErrorLog() != null);
		p.reset();
		assertTrue(p.getParserErrorLog() == null);
		assertTrue(p.getAbsoluteTablesRead().isEmpty());
	}

	@Test
	public void testExasolImportFromOracle() throws Exception {
		StrictSQLParser p = parse("IMPORT INTO sales (id, v) FROM ORA AT 'orahost:1521/ORCL' USER 'scott' IDENTIFIED BY 'tiger' TABLE emp (id, v)");
		assertEquals("[dflt.sales]", p.getAbsoluteTablesWritten().toString());
		assertTrue(p.getAbsoluteTablesRead().isEmpty());
		assertEquals(1, p.getRemoteTablesRead().size());
		RemoteTable t = p.getRemoteTablesRead().get(0);
		assertEquals("ORA", t.getType());
		assertEquals("orahost:1521/ORCL", t.getConnection());
		assertEquals("scott", t.getUser());
		assertEquals("emp", t.getTableName());
	}

	@Test
	public void testExasolImportStatement() throws Exception {
		StrictSQLParser p = parse("IMPORT INTO raw.orders FROM JDBC DRIVER='MySQL' AT 'jdbc:mysql://myhost:3306/shop' USER 'u' IDENTIFIED BY 'p' "
				+ "STATEMENT 'select o.id from orders o join crm.customers c on c.id = o.cid where o.x = ''A'''");
		assertEquals("[raw.orders]", p.getAbsoluteTablesWritten().toString());
		assertEquals(2, p.getRemoteTablesRead().size());
		assertEquals("orders", p.getRemoteTablesRead().get(0).getTableName());
		assertEquals("crm.customers", p.getRemoteTablesRead().get(1).getTableName());
	}

	@Test
	public void testExasolImportConnectionNameAndFile() throws Exception {
		StrictSQLParser p = parse("import into t1 from exa at MY_EXA_CONN table other.t2;\nIMPORT INTO t3 FROM LOCAL CSV FILE '/tmp/a.csv' COLUMN SEPARATOR = ';'");
		assertEquals("[dflt.t1, dflt.t3]", p.getAbsoluteTablesWritten().toString());
		assertEquals(1, p.getRemoteTablesRead().size());
		assertTrue(p.getRemoteTablesRead().get(0).isConnectionName());
		assertEquals("MY_EXA_CONN", p.getRemoteTablesRead().get(0).getConnection());
	}

	@Test
	public void testExasolExport() throws Exception {
		StrictSQLParser p = parse("EXPORT dwh.fact INTO JDBC AT 'jdbc:postgresql://pghost:5432/rep' USER 'r' IDENTIFIED BY 'x' "
				+ "TABLE rep_fact CREATED BY 'create table rep_fact (id int)' REPLACE;\n"
				+ "export (select f.id from fact f join dim d on d.id = f.did) into ora at 'orarep:1521/REP' user 'rep' identified by 'x' table rep.f2 truncate;\n"
				+ "EXPORT t9 INTO EXA AT '10.0.0.1..3:8563' USER 'sys' IDENTIFIED BY 'x' STATEMENT 'insert into target.t9 values (?)';\n"
				+ "EXPORT t10 INTO LOCAL CSV FILE '/tmp/b.csv'");
		assertEquals("[dwh.fact, dflt.fact, dflt.dim, dflt.t9, dflt.t10]", p.getAbsoluteTablesRead().toString());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
		assertEquals(3, p.getRemoteTablesWritten().size());
		assertEquals("rep_fact", p.getRemoteTablesWritten().get(0).getTableName());
		assertEquals("rep.f2", p.getRemoteTablesWritten().get(1).getTableName());
		assertEquals("target.t9", p.getRemoteTablesWritten().get(2).getTableName());
		assertEquals(1, p.getRemoteTablesCreated().size());
		assertEquals("rep_fact", p.getRemoteTablesCreated().get(0).getTableName());
	}

	@Test
	public void testDropTable() throws Exception {
		StrictSQLParser p = parse("drop table if exists old_t;\ndrop table core.old2;\ndrop view v_old;\n"
				+ "create temporary table tmp1 as select a from s1;\ndrop table tmp1");
		assertEquals("[dflt.old_t, core.old2]", p.getAbsoluteTablesDropped().toString());
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
	}

	@Test
	public void testDropTableFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseStatementFromCodeSimple("DROP TABLE IF EXISTS Old_T CASCADE %%%");
		assertEquals("[dflt.old_t]", p.getAbsoluteTablesDropped().toString());
	}

	@Test
	public void testAlterTableRename() throws Exception {
		StrictSQLParser p = parse("ALTER TABLE core.a RENAME TO b;\nalter table c rename to x.d;\nALTER TABLE e RENAME COLUMN x TO y;\nALTER TABLE f ADD COLUMN z int");
		// the renamed table stays in its schema
		assertEquals("[core.a, dflt.c]", p.getAbsoluteTablesDropped().toString());
		assertEquals("[core.b, x.d]", p.getAbsoluteTablesCreated().toString());
	}

	@Test
	public void testRenameTable() throws Exception {
		StrictSQLParser p = parse("RENAME TABLE a TO b, s.c TO s.d");
		assertEquals("[dflt.a, s.c]", p.getAbsoluteTablesDropped().toString());
		assertEquals("[dflt.b, s.d]", p.getAbsoluteTablesCreated().toString());
	}

	@Test
	public void testAlterTableRenameFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseStatementFromCodeSimple("alter table if exists core.Old_A rename to New_A");
		assertEquals("[core.old_a]", p.getAbsoluteTablesDropped().toString());
		assertEquals("[core.new_a]", p.getAbsoluteTablesCreated().toString());
		p.reset();
		p.parseStatementFromCodeSimple("rename table a to b, c to d;");
		assertEquals("[dflt.a, dflt.c]", p.getAbsoluteTablesDropped().toString());
		assertEquals("[dflt.b, dflt.d]", p.getAbsoluteTablesCreated().toString());
	}

	@Test
	public void testSpRename() throws Exception {
		StrictSQLParser p = parse("EXEC sp_rename 'sales.old_orders', 'orders';\n"
				+ "-- comment\nexecute sys.sp_rename @objname = N'[dbo].[t_a]', @newname = N't_b', @objtype = 'OBJECT';\n"
				+ "sp_rename 'c', 'd';\n"
				+ "EXEC sp_rename 'dbo.t_x.col1', 'col2', 'COLUMN';\n"
				+ "exec sp_rename @newname = 'f_new', @objname = 'f_old'");
		// the table stays in its schema, a column rename is ignored
		assertEquals("[sales.old_orders, dbo.t_a, dflt.c, dflt.f_old]", p.getAbsoluteTablesDropped().toString());
		assertEquals("[sales.orders, dbo.t_b, dflt.d, dflt.f_new]", p.getAbsoluteTablesCreated().toString());
		assertTrue(p.getAbsoluteTablesRead().isEmpty());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
	}

	@Test
	public void testSelectInto() throws Exception {
		StrictSQLParser p = parse("SELECT a, b INTO new_t FROM src s JOIN s2 ON s.id = s2.id;\n"
				+ "select * into dbo.t2 from (select x from s3) q;\n"
				+ "with c as (select 1 x from s11) select * into t12 from c;\n"
				+ "SELECT * INTO #tmp FROM s4;\n"
				+ "insert into t13 select * from #tmp");
		assertEquals("[dflt.new_t, dbo.t2, dflt.t12]", p.getAbsoluteTablesCreated().toString());
		assertEquals("[dflt.src, dflt.s2, dflt.s3, dflt.s11, dflt.s4]", p.getAbsoluteTablesRead().toString());
		// SELECT INTO fills the table, the MSSQL temporary table is left out
		assertEquals("[dflt.new_t, dbo.t2, dflt.t12, dflt.t13]", p.getAbsoluteTablesWritten().toString());
	}

	@Test
	public void testSelectIntoVariables() throws Exception {
		StrictSQLParser p = parse("select a, b into v1, v2 from s8;\nselect a into @v from s9;\nselect a, b into @v1, @v2 from s10");
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
		assertEquals("[dflt.s8, dflt.s9, dflt.s10]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testSelectIntoFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseStatementFromCodeSimple("SELECT * INTO UNLOGGED t6 FROM s6");
		assertEquals("[dflt.t6]", p.getAbsoluteTablesCreated().toString());
		assertEquals("[dflt.t6]", p.getAbsoluteTablesWritten().toString());
		p.reset();
		p.parseStatementFromCodeSimple("SELECT * INTO TEMP tmp2 FROM s5");
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
		p.reset();
		p.parseStatementFromCodeSimple("SELECT a INTO OUTFILE '/tmp/x' FROM s10");
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
		assertEquals("[dflt.s10]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testCreateTableLike() throws Exception {
		StrictSQLParser p = parse("CREATE TABLE new_t LIKE core.old_t;\n"
				+ "create table if not exists s.n2 like o2;\n"
				+ "CREATE TABLE n3 (LIKE o3 INCLUDING ALL);\n"
				+ "create table n5 (like o5 including defaults, extra int);\n"
				+ "CREATE TABLE n7 LIKE o7 INCLUDING DEFAULTS;\n"
				+ "create or replace table n8 like o8;\n"
				+ "CREATE TEMPORARY TABLE tmp1 LIKE o6;\n"
				+ "insert into n8 select * from tmp1;\n"
				+ "create table n9 (like_col int)");
		assertEquals("[dflt.new_t, s.n2, dflt.n3, dflt.n5, dflt.n7, dflt.n8, dflt.n9]", p.getAbsoluteTablesCreated().toString());
		// the template is not read, the temporary table is left out
		assertTrue(p.getAbsoluteTablesRead().isEmpty());
		assertEquals("[dflt.n8]", p.getAbsoluteTablesWritten().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testCreateTableAsSelect() throws Exception {
		StrictSQLParser p = parse("CREATE TABLE n1 AS SELECT a FROM s1;\n"
				+ "create table s.n2 as (select a from s2 join s3 on s2.id = s3.id);\n"
				+ "CREATE TABLE n3 AS WITH c AS (SELECT 1 x FROM s4) SELECT * FROM c;\n"
				+ "CREATE TABLE n5 AS (SELECT * FROM s6) WITH DATA;\n"
				+ "CREATE TABLE n4 AS SELECT * FROM s5 WITH NO DATA;\n"
				+ "CREATE TABLE n6 AS (SELECT * FROM s7) DEFINITION ONLY;\n"
				+ "CREATE TEMPORARY TABLE t7 AS SELECT * FROM s8;\n"
				+ "CREATE TABLE n9 (a int, b varchar(10))");
		assertEquals("[dflt.n1, s.n2, dflt.n3, dflt.n5, dflt.n4, dflt.n6, dflt.n9]", p.getAbsoluteTablesCreated().toString());
		// filled: not with WITH NO DATA, DEFINITION ONLY, a temporary table or without select
		assertEquals("[dflt.n1, s.n2, dflt.n3, dflt.n5]", p.getAbsoluteTablesWritten().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testCreateTableAsSelectFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseStatementFromCodeSimple("CREATE TABLE n1 AS SELECT a FROM s1 %%%");
		assertEquals("[dflt.n1]", p.getAbsoluteTablesCreated().toString());
		assertEquals("[dflt.n1]", p.getAbsoluteTablesWritten().toString());
		p.reset();
		p.parseStatementFromCodeSimple("CREATE TABLE n2 AS SELECT a FROM s2 WITH NO DATA");
		assertEquals("[dflt.n2]", p.getAbsoluteTablesCreated().toString());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
	}

	@Test
	public void testInsertOverwrite() throws Exception {
		StrictSQLParser p = parse("INSERT OVERWRITE TABLE t1 SELECT a FROM s1;\n"
				+ "insert overwrite table db.t2 partition (dt='2024-01-01') select a from s2 join s3 on s2.id = s3.id;\n"
				+ "INSERT OVERWRITE INTO t3 SELECT * FROM s4;\n"
				+ "INSERT OVERWRITE t4 SELECT * FROM s5;\n"
				+ "insert overwrite t5 (a, b) select a, b from s6;\n"
				+ "INSERT INTO TABLE t11 SELECT * FROM s11;\n"
				+ "with c as (select * from s12) insert overwrite table t12 select * from c;\n"
				+ "INSERT OVERWRITE TABLE t13 PARTITION (dt) IF NOT EXISTS SELECT a, dt FROM s13");
		assertEquals("[dflt.t1, db.t2, dflt.t3, dflt.t4, dflt.t5, dflt.t11, dflt.t12, dflt.t13]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.s1, dflt.s2, dflt.s3, dflt.s4, dflt.s5, dflt.s6, dflt.s11, dflt.s12, dflt.s13]", p.getAbsoluteTablesRead().toString());
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testInsertOverwriteDirectoryAndMultiInsert() throws Exception {
		StrictSQLParser p = parse("INSERT OVERWRITE LOCAL DIRECTORY '/tmp/out' ROW FORMAT DELIMITED FIELDS TERMINATED BY ',' SELECT * FROM s7;\n"
				+ "INSERT OVERWRITE DIRECTORY 's3://b/x' STORED AS PARQUET SELECT * FROM s8;\n"
				+ "FROM s9 x JOIN s10 y ON x.id = y.id\nINSERT OVERWRITE TABLE t9 SELECT x.a\nINSERT INTO TABLE t10 PARTITION (dt='1') SELECT y.b");
		// a directory is a file: only the tables read
		assertEquals("[dflt.s7, dflt.s8, dflt.s9, dflt.s10]", p.getAbsoluteTablesRead().toString());
		assertEquals("[dflt.t9, dflt.t10]", p.getAbsoluteTablesWritten().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testInsertIgnoreVariants() throws Exception {
		StrictSQLParser p = parse("INSERT IGNORE INTO t1 SELECT a FROM s1;\n"
				+ "insert ignore into db.t2 (a, b) values (1, 2);\n"
				+ "INSERT IGNORE t3 SELECT * FROM s3;\n"
				+ "INSERT LOW_PRIORITY IGNORE INTO t4 SELECT * FROM s4;\n"
				+ "insert ignore into t5 select * from s5 on duplicate key update a = values(a);\n"
				+ "INSERT IGNORE INTO t6 SET a = 1;\n"
				+ "INSERT IGNORE INTO t9 PARTITION (p1) SELECT * FROM s9");
		assertEquals("[dflt.t1, db.t2, dflt.t3, dflt.t4, dflt.t5, dflt.t6, dflt.t9]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.s1, dflt.s3, dflt.s4, dflt.s5, dflt.s9]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testInsertIgnoreFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		p.parseStatementFromCodeSimple("INSERT IGNORE INTO t1 SELECT a FROM s1 %%%");
		assertEquals("[dflt.t1]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.s1]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testInsertOnConflictPostgres() throws Exception {
		StrictSQLParser p = parse("INSERT INTO t1 (id, a) VALUES (1, 'x') ON CONFLICT DO NOTHING;\n"
				+ "insert into core.t2 (id, a) select id, a from s2 on conflict (id) do nothing;\n"
				+ "INSERT INTO t3 (id, a) SELECT s.id, s.a FROM s3 s JOIN s4 ON s4.id = s.id ON CONFLICT (id) DO UPDATE SET a = EXCLUDED.a;\n"
				+ "INSERT INTO t4 AS t (id, a) VALUES (1, 2) ON CONFLICT ON CONSTRAINT t4_pk DO UPDATE SET a = t.a + EXCLUDED.a WHERE t.a < 10;\n"
				+ "insert into t5 (id, a) select id, a from s5 on conflict (id) where a is not null do update set a = excluded.a;\n"
				+ "INSERT INTO t6 (id, a) SELECT id, a FROM s6 ON CONFLICT (id) DO UPDATE SET a = (SELECT max(a) FROM s7 WHERE s7.id = EXCLUDED.id);\n"
				+ "INSERT INTO t8 (id) VALUES (1) ON CONFLICT (id) DO NOTHING RETURNING id;\n"
				+ "with src as (select * from s9) insert into t9 select * from src on conflict (id) do update set a = excluded.a, b = excluded.b;\n"
				+ "INSERT INTO t10 (id, a) VALUES (1, 2) ON CONFLICT (lower(a)) DO NOTHING");
		assertEquals("[dflt.t1, core.t2, dflt.t3, dflt.t4, dflt.t5, dflt.t6, dflt.t8, dflt.t9, dflt.t10]", p.getAbsoluteTablesWritten().toString());
		// the subquery of DO UPDATE is read too, EXCLUDED is no table
		assertEquals("[dflt.s2, dflt.s3, dflt.s4, dflt.s5, dflt.s7, dflt.s6, dflt.s9]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testMergeSnowflake() throws Exception {
		StrictSQLParser p = parse("MERGE INTO t1 USING s1 ON t1.id = s1.id WHEN MATCHED THEN UPDATE SET t1.a = s1.a WHEN NOT MATCHED THEN INSERT (id, a) VALUES (s1.id, s1.a);\n"
				+ "merge into dwh.core.t2 as tgt using (select id, a from stage.s2 join stage.s3 on s2.id = s3.id) as src on tgt.id = src.id when matched then update set tgt.a = src.a;\n"
				+ "MERGE INTO t3 tgt USING s4 src ON tgt.id = src.id WHEN MATCHED AND src.del = 1 THEN DELETE WHEN MATCHED THEN UPDATE SET a = src.a WHEN NOT MATCHED AND src.del = 0 THEN INSERT VALUES (src.id, src.a);\n"
				+ "MERGE INTO t5 USING s6 ON t5.id = s6.id WHEN MATCHED THEN UPDATE ALL BY NAME WHEN NOT MATCHED THEN INSERT ALL BY NAME;\n"
				+ "MERGE INTO t6 USING (WITH c AS (SELECT * FROM s7) SELECT * FROM c) s ON t6.id = s.id WHEN MATCHED THEN UPDATE SET a = s.a;\n"
				+ "MERGE INTO t7 USING s8 ON t7.id = s8.id WHEN MATCHED THEN UPDATE SET a = (SELECT max(b) FROM s9 WHERE s9.id = s8.id);\n"
				+ "MERGE INTO t8 USING s10 ON t8.id = s10.id AND t8.dt = '2024-01-01'::date WHEN MATCHED THEN UPDATE SET a = s10.a");
		assertEquals("[dflt.t1, dwh.core.t2, dflt.t3, dflt.t5, dflt.t6, dflt.t7, dflt.t8]", p.getAbsoluteTablesWritten().toString());
		// subqueries in the WHEN clauses are read too
		assertEquals("[dflt.s1, stage.s2, stage.s3, dflt.s4, dflt.s6, dflt.s7, dflt.s8, dflt.s9, dflt.s10]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testMergeFallback() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dflt");
		// JSON path of Snowflake: JSqlParser fails, the fallback finds target and source
		p.parseStatementFromCodeSimple("MERGE INTO t10 USING s11 ON t10.id = s11.id WHEN MATCHED THEN UPDATE SET t10.v = PARSE_JSON(s11.j):name::string");
		assertEquals("[dflt.t10]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.s11]", p.getAbsoluteTablesRead().toString());
		p.reset();
		// a stage is a file, no table
		p.parseStatementFromCodeSimple("MERGE INTO t9 USING @my_stage s ON t9.id = s.id WHEN NOT MATCHED THEN INSERT (id) VALUES (s.id)");
		assertEquals("[dflt.t9]", p.getAbsoluteTablesWritten().toString());
		assertTrue(p.getAbsoluteTablesRead().isEmpty());
	}

	@Test
	public void testSnowflakeJsonPathsAndStages() throws Exception {
		StrictSQLParser p = parse("select v:customer.name::string as n, v:\"Order Id\"::number, v:items[0].sku from raw.events e where v:type = 'order' and e.ts > '2024-01-01 10:30:00';\n"
				+ "insert into core.orders select s.$1:id::number, s.$2 from @stage.loads/orders/ (file_format => 'csv_fmt', pattern => '.*[.]csv') s;\n"
				+ "select f.value:id::number from raw.docs d, lateral flatten(input => d.v:items) f;\n"
				+ "select a.id from t1 a join @~/x.csv b on a.id = b.$1;\n"
				+ "select * from @%t2;\n"
				+ "MERGE INTO t9 USING (SELECT $1 id, $2 a FROM @my_stage/f.csv) s ON t9.id = s.id WHEN NOT MATCHED THEN INSERT (id, a) VALUES (s.id, s.a);\n"
				+ "MERGE INTO t10 USING s11 ON t10.id = s11.id WHEN MATCHED THEN UPDATE SET t10.v = PARSE_JSON(s11.j):name::string;\n"
				+ "create table core.t5 as select v:a::string a from raw.s5");
		// stages are files, no tables
		assertEquals("[raw.events, raw.docs, dflt.t1, dflt.s11, raw.s5]", p.getAbsoluteTablesRead().toString());
		assertEquals("[core.orders, dflt.t9, dflt.t10, core.t5]", p.getAbsoluteTablesWritten().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testNormalizeSnowflakeSyntax() {
		// strings, bind variables, casts and assignments stay unchanged
		assertEquals("select '12:30', a::int, x from t where b = :v and c := 1",
				StrictSQLParser.normalizeSnowflakeSyntax("select '12:30', a::int, x from t where b = :v and c := 1"));
		assertEquals("select v::string, s.c1 from dual s",
				StrictSQLParser.normalizeSnowflakeSyntax("select v:a.\"B c\"[2].d::string, s.$1:x from @st/p (file_format => 'f') s"));
	}

	@Test
	public void testCopyIntoSnowflake() throws Exception {
		StrictSQLParser p = parse("COPY INTO raw.orders FROM @stage.loads/orders/ FILE_FORMAT = (FORMAT_NAME = 'csv_fmt') PATTERN = '.*[.]csv' ON_ERROR = CONTINUE;\n"
				+ "copy into t2 (id, name) from (select $1:id::number, $1:name::string from @my_stage/x.json t) file_format = (type = json);\n"
				+ "COPY INTO \"DB\".\"S\".\"T3\" FROM 's3://bucket/path/' CREDENTIALS = (AWS_KEY_ID = 'x' AWS_SECRET_KEY = 'y') FILE_FORMAT = (TYPE = PARQUET);\n"
				+ "COPY INTO t4 FROM @%t4 FILES = ('a.csv', 'b.csv') PURGE = TRUE;\n"
				+ "COPY INTO t6 FROM @st/f.csv VALIDATION_MODE = RETURN_ERRORS;\n"
				+ "COPY INTO @unload_stage/out/ FROM core.orders FILE_FORMAT = (TYPE = CSV) HEADER = TRUE;\n"
				+ "copy into @~/export/ from (select o.id, c.name from core.orders o join core.customers c on c.id = o.cid where o.dt > '2024-01-01') overwrite = true;\n"
				+ "COPY INTO 's3://bucket/unload/' FROM (SELECT * FROM core.t5) STORAGE_INTEGRATION = s3_int");
		// load: the table is written (not with VALIDATION_MODE), the stages and files are no tables
		assertEquals("[raw.orders, dflt.t2, DB.S.T3, dflt.t4]", p.getAbsoluteTablesWritten().toString());
		// unload: the tables are read
		assertEquals("[core.orders, core.customers, core.t5]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testUnloadRedshift() throws Exception {
		StrictSQLParser p = parse("UNLOAD ('select * from sales.orders') TO 's3://bucket/orders_' IAM_ROLE 'arn:aws:iam::123:role/r' FORMAT AS PARQUET;\n"
				+ "unload ('select o.id, c.name from orders o join crm.customers c on c.id = o.cid where o.status = ''open''') to 's3://b/x/' iam_role default csv header parallel off allowoverwrite;\n"
				+ "UNLOAD ('WITH x AS (SELECT * FROM stage.events) SELECT * FROM x') TO 's3://b/e/' CREDENTIALS 'aws_access_key_id=a;aws_secret_access_key=b' DELIMITER '|' GZIP;\n"
				+ "UNLOAD ('select * from t1 where a = \\'x\\'') TO 's3://b/t1/' IAM_ROLE 'r';\n"
				+ "-- export\nUNLOAD('select a from public.t2') TO 's3://b/t2/' IAM_ROLE 'r' PARTITION BY (a) MANIFEST");
		// the tables of the queries are read, the target is a file
		assertEquals("[sales.orders, dflt.orders, crm.customers, stage.events, dflt.t1, public.t2]", p.getAbsoluteTablesRead().toString());
		assertTrue(p.getAbsoluteTablesWritten().isEmpty());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testCopyRedshiftAndPostgres() throws Exception {
		StrictSQLParser p = parse("COPY sales.orders FROM 's3://bucket/orders/' IAM_ROLE 'arn:aws:iam::123:role/r' FORMAT AS PARQUET;\n"
				+ "copy stage.events (id, ts, payload) from 's3://b/e/manifest' iam_role default manifest json 'auto' gzip timeformat 'auto';\n"
				+ "COPY t1 FROM 's3://b/t1/' CREDENTIALS 'aws_access_key_id=a;aws_secret_access_key=b' DELIMITER '|' IGNOREHEADER 1 NOLOAD;\n"
				+ "COPY \"Public\".\"T2\" FROM 'dynamodb://ProductCatalog' IAM_ROLE 'r' READRATIO 50;\n"
				+ "COPY t3 FROM STDIN WITH (FORMAT csv);\n"
				+ "COPY t4 TO '/tmp/t4.csv' WITH (FORMAT csv, HEADER);\n"
				+ "COPY (SELECT o.id FROM core.orders o JOIN core.items i ON i.oid = o.id WHERE o.s = 'x') TO STDOUT WITH CSV");
		// COPY ... FROM loads (not with NOLOAD), COPY ... TO unloads
		assertEquals("[sales.orders, stage.events, Public.T2, dflt.t3]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[dflt.t4, core.orders, core.items]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testExasolImportAndMergeScript() throws Exception {
		StrictSQLParser p = parse("-- Exasol load\n"
				+ "IMPORT INTO stage.orders_imp (id, amount, status) FROM JDBC AT my_mysql_conn STATEMENT 'select id, amount, status from shop.orders where dt > ''2024-01-01''';\n"
				+ "IMPORT INTO stage.cust_imp FROM ORA AT 'orahost:1521/ORCL' USER 'scott' IDENTIFIED BY 'tiger' TABLE crm.customers (id, name);\n"
				+ "IMPORT INTO stage.files_imp FROM LOCAL CSV FILE '/tmp/f.csv' COLUMN SEPARATOR = ';' SKIP = 1;\n"
				+ "MERGE INTO dwh.orders t USING stage.orders_imp s ON (t.id = s.id)\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.amount = s.amount WHERE s.status <> 'X' DELETE WHERE s.status = 'X'\n"
				+ "  WHEN NOT MATCHED THEN INSERT VALUES (s.id, s.amount, s.status) WHERE s.status <> 'X';\n"
				+ "MERGE INTO dwh.customers t USING (SELECT c.id, c.name, r.region FROM stage.cust_imp c JOIN dwh.regions r ON r.id = c.rid) s ON (t.id = s.id)\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.name = s.name, t.region = s.region\n"
				+ "  WHEN NOT MATCHED THEN INSERT (id, name, region) VALUES (s.id, s.name, s.region);\n"
				+ "MERGE INTO dwh.t3 t USING stage.s3 s ON t.id = s.id WHEN MATCHED THEN DELETE;\n"
				+ "EXPORT (SELECT * FROM dwh.orders WHERE amount > 0) INTO EXA AT 'exa2:8563' USER 'sys' IDENTIFIED BY 'x' TABLE archive.orders TRUNCATE");
		// local Exasol tables
		assertEquals("[stage.orders_imp, stage.cust_imp, stage.files_imp, dwh.orders, dwh.customers, dwh.t3]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[stage.orders_imp, stage.cust_imp, dwh.regions, stage.s3, dwh.orders]", p.getAbsoluteTablesRead().toString());
		// tables of the other databases
		assertEquals(2, p.getRemoteTablesRead().size());
		RemoteTable jdbc = p.getRemoteTablesRead().get(0);
		assertEquals("JDBC", jdbc.getType());
		assertTrue(jdbc.isConnectionName());
		assertEquals("my_mysql_conn", jdbc.getConnection());
		assertEquals("shop.orders", jdbc.getTableName());
		RemoteTable ora = p.getRemoteTablesRead().get(1);
		assertEquals("ORA", ora.getType());
		assertEquals("orahost:1521/ORCL", ora.getConnection());
		assertEquals("crm.customers", ora.getTableName());
		assertEquals(1, p.getRemoteTablesWritten().size());
		assertEquals("archive.orders", p.getRemoteTablesWritten().get(0).getTableName());
		assertTrue(p.getAbsoluteTablesCreated().isEmpty());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testOracleMerge() throws Exception {
		StrictSQLParser p = parse("MERGE INTO dwh.orders t USING stage.orders s ON (t.id = s.id)\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.amount = s.amount WHERE s.status <> 'X' DELETE WHERE s.status = 'X'\n"
				+ "  WHEN NOT MATCHED THEN INSERT (id, amount) VALUES (s.id, s.amount) WHERE s.status <> 'X';\n"
				+ "MERGE /*+ APPEND */ INTO dwh.customers t USING (SELECT c.id, c.name FROM stage.cust c JOIN dwh.regions r ON r.id = c.rid) s ON (t.id = s.id)\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.name = s.name;\n"
				+ "MERGE INTO t3 USING (SELECT 1 id FROM dual) s ON (t3.id = s.id) WHEN NOT MATCHED THEN INSERT (id) VALUES (s.id)");
		assertEquals("[dwh.orders, dwh.customers, dflt.t3]", p.getAbsoluteTablesWritten().toString());
		// dual is no table
		assertEquals("[stage.orders, stage.cust, dwh.regions]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testOracleInsertAll() throws Exception {
		StrictSQLParser p = parse("INSERT ALL INTO t1 (a) VALUES (x) INTO t2 (b) VALUES (y) INTO dwh.t3 VALUES (x, y) SELECT x, y FROM stage.src;\n"
				+ "INSERT ALL WHEN amount > 1000 THEN INTO big_orders (id) VALUES (id) WHEN amount <= 1000 THEN INTO small_orders (id) VALUES (id)\n"
				+ "  SELECT o.id, o.amount FROM stage.orders o JOIN stage.items i ON i.oid = o.id;\n"
				+ "INSERT FIRST WHEN status = 'A' THEN INTO active_c VALUES (id) ELSE INTO other_c VALUES (id) SELECT id, status FROM crm.customers;\n"
				+ "insert /*+ append */ all into t7 values (1) into t8 values (2) select * from dual");
		// all targets are written, the tables of the final query are read
		assertEquals("[dflt.t1, dflt.t2, dwh.t3, dflt.big_orders, dflt.small_orders, dflt.active_c, dflt.other_c, dflt.t7, dflt.t8]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[stage.src, stage.orders, stage.items, crm.customers]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testMssqlMerge() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dbo");
		p.parseScriptFromCode("MERGE INTO dbo.orders AS tgt USING stage.orders AS src ON tgt.id = src.id\n"
				+ "  WHEN MATCHED AND src.amount <> tgt.amount THEN UPDATE SET tgt.amount = src.amount\n"
				+ "  WHEN NOT MATCHED BY TARGET THEN INSERT (id, amount) VALUES (src.id, src.amount)\n"
				+ "  WHEN NOT MATCHED BY SOURCE THEN DELETE;\n"
				+ "MERGE [dwh].[customers] WITH (HOLDLOCK) AS t USING (SELECT c.id, c.name FROM [stage].[cust] c JOIN dwh.regions r ON r.id = c.rid) AS s ON t.id = s.id\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.name = s.name WHEN NOT MATCHED THEN INSERT (id, name) VALUES (s.id, s.name);\n"
				+ "MERGE dbo.t3 AS t USING dbo.s3 AS s ON t.id = s.id WHEN MATCHED THEN DELETE OUTPUT $action, deleted.id INTO dbo.merge_log (action, id);\n"
				+ "WITH src AS (SELECT id, a FROM stage.s4) MERGE INTO dbo.t4 AS t USING src ON t.id = src.id WHEN MATCHED THEN UPDATE SET t.a = src.a;\n"
				+ "MERGE TOP (100) dbo.t5 AS t USING stage.s5 AS s ON t.id = s.id WHEN NOT MATCHED THEN INSERT DEFAULT VALUES;\n"
				+ "MERGE INTO dbo.t6 AS t USING #tmp AS s ON t.id = s.id WHEN MATCHED THEN UPDATE SET t.[output] = s.[output] OUTPUT inserted.* INTO @log;\n"
				+ "MERGE dbo.t7 AS t USING stage.s7 AS s ON t.id = s.id WHEN MATCHED THEN UPDATE SET t.a = s.a OPTION (MAXDOP 1);");
		// the OUTPUT INTO table is written too, a table variable and a temporary table are no tables
		assertEquals("[dbo.orders, dwh.customers, dbo.merge_log, dbo.t3, dbo.t4, dbo.t5, dbo.t6, dbo.t7]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[stage.orders, stage.cust, dwh.regions, dbo.s3, stage.s4, stage.s5, stage.s7]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testPostgresMerge() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("public");
		p.parseScriptFromCode("MERGE INTO core.orders t USING stage.orders s ON t.id = s.id\n"
				+ "  WHEN MATCHED AND s.deleted THEN DELETE WHEN MATCHED THEN UPDATE SET amount = s.amount\n"
				+ "  WHEN NOT MATCHED THEN INSERT (id, amount) VALUES (s.id, s.amount);\n"
				+ "merge into core.customers as t using (select c.id, c.name from stage.cust c join core.regions r on r.id = c.rid) as s on t.id = s.id when matched then update set name = s.name;\n"
				+ "MERGE INTO t3 USING s3 ON t3.id = s3.id WHEN MATCHED THEN DO NOTHING WHEN NOT MATCHED THEN DO NOTHING;\n"
				+ "MERGE INTO t4 USING s4 ON t4.id = s4.id WHEN NOT MATCHED THEN INSERT DEFAULT VALUES;\n"
				+ "MERGE INTO t5 USING s5 ON t5.id = s5.id WHEN NOT MATCHED BY SOURCE THEN DELETE WHEN NOT MATCHED BY TARGET THEN INSERT VALUES (s5.id);\n"
				+ "MERGE INTO t6 USING s6 ON t6.id = s6.id WHEN MATCHED THEN UPDATE SET a = s6.a RETURNING merge_action(), t6.*;\n"
				+ "WITH src AS (SELECT * FROM stage.s7) MERGE INTO t7 USING src ON t7.id = src.id WHEN MATCHED THEN UPDATE SET a = src.a;\n"
				+ "MERGE INTO ONLY t8 USING s8 ON t8.id = s8.id WHEN NOT MATCHED THEN INSERT (id) OVERRIDING SYSTEM VALUE VALUES (s8.id);\n"
				+ "MERGE INTO t9 USING s9 ON t9.id = s9.id WHEN MATCHED THEN UPDATE SET a = (SELECT max(b) FROM s10 WHERE s10.id = s9.id), j = s9.j::jsonb");
		assertEquals("[core.orders, core.customers, public.t3, public.t4, public.t5, public.t6, public.t7, public.t8, public.t9]", p.getAbsoluteTablesWritten().toString());
		assertEquals("[stage.orders, stage.cust, core.regions, public.s3, public.s4, public.s5, public.s6, stage.s7, public.s8, public.s9, public.s10]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testDb2Merge() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("inst1");
		p.parseScriptFromCode("MERGE INTO dwh.orders AS t USING (SELECT id, amount FROM stage.orders) AS s ON t.id = s.id\n"
				+ "  WHEN MATCHED THEN UPDATE SET t.amount = s.amount WHEN NOT MATCHED THEN INSERT (id, amount) VALUES (s.id, s.amount);\n"
				+ "MERGE INTO dwh.customers t USING stage.cust s ON t.id = s.id\n"
				+ "  WHEN MATCHED AND s.deleted = 1 THEN DELETE WHEN MATCHED THEN UPDATE SET (name, region) = (s.name, s.region)\n"
				+ "  WHEN NOT MATCHED AND s.deleted = 0 THEN INSERT VALUES (s.id, s.name, s.region) ELSE IGNORE;\n"
				+ "MERGE INTO t3 USING (VALUES (1, 'a'), (2, 'b')) AS s (id, x) ON t3.id = s.id WHEN NOT MATCHED THEN INSERT (id, x) VALUES (s.id, s.x);\n"
				+ "MERGE INTO t4 USING s4 ON t4.id = s4.id WHEN MATCHED AND s4.a < 0 THEN SIGNAL SQLSTATE '70001' SET MESSAGE_TEXT = 'negative'\n"
				+ "  WHEN MATCHED THEN UPDATE SET a = s4.a WHEN NOT MATCHED AND s4.a < 0 THEN SIGNAL SQLSTATE '70002';\n"
				+ "MERGE INTO t5 USING TABLE (SELECT o.id FROM stage.o5 o JOIN stage.i5 i ON i.oid = o.id) s ON t5.id = s.id WHEN MATCHED THEN DELETE;\n"
				+ "MERGE INTO t6 USING s6 ON t6.id = s6.id WHEN MATCHED THEN UPDATE SET a = s6.a, ts = CURRENT TIMESTAMP");
		assertEquals("[dwh.orders, dwh.customers, inst1.t3, inst1.t4, inst1.t5, inst1.t6]", p.getAbsoluteTablesWritten().toString());
		// USING TABLE (select): the tables of the query are read
		assertEquals("[stage.orders, stage.cust, inst1.s4, stage.o5, stage.i5, inst1.s6]", p.getAbsoluteTablesRead().toString());
		assertNull(p.getParserErrorLog());
	}

	@Test
	public void testSQLTableParts() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setDefaultSchema("dbo");
		p.setDefaultDatabase("sales");
		p.parseScriptFromCode("insert into archive.dbo.orders_old select * from dbo.orders o join customers c on c.id = o.cid;\n"
				+ "create table stage.t_new as select * from srv1.erp.app.items;\n"
				+ "drop table Stage.T_Old");
		List<SQLTable> read = p.getTablesRead();
		assertEquals("[sales.dbo.orders, sales.dbo.customers, srv1.erp.app.items]", read.toString());
		SQLTable orders = read.get(0);
		assertEquals("sales", orders.getDatabaseName());
		assertEquals("dbo", orders.getSchemaName());
		assertEquals("orders", orders.getTableName());
		// more than three parts (linked server): the leading parts stay in the database
		SQLTable items = read.get(2);
		assertEquals("srv1.erp", items.getDatabaseName());
		assertEquals("app", items.getSchemaName());
		assertEquals("items", items.getTableName());
		SQLTable old = p.getTablesWritten().get(0);
		assertEquals("archive", old.getDatabaseName());
		assertEquals("dbo", old.getSchemaName());
		assertEquals("orders_old", old.getTableName());
		assertEquals("[sales.stage.t_new]", p.getTablesCreated().toString());
		// absolute names: database.schema.table
		assertEquals("[sales.dbo.orders, sales.dbo.customers, srv1.erp.app.items]", p.getAbsoluteTablesRead().toString());
		assertEquals("archive.dbo.orders_old", p.getAbsoluteTablesWritten().get(0));
		assertEquals("[sales.stage.t_new]", p.getAbsoluteTablesCreated().toString());
		assertEquals("[sales.Stage.T_Old]", p.getAbsoluteTablesDropped().toString());
		assertEquals("sales.dbo.orders", orders.getAbsoluteName());
		// the parts keep the case, equals ignores it
		SQLTable dropped = p.getTablesDropped().get(0);
		assertEquals("Stage", dropped.getSchemaName());
		assertEquals("T_Old", dropped.getTableName());
		assertEquals(new SQLTable("SALES", "stage", "t_old"), dropped);
		assertEquals(new SQLTable("SALES", "stage", "t_old").hashCode(), dropped.hashCode());
	}

	@Test
	public void testSQLTablePartsMysql() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.setSchemaIsDatabase(true);
		p.setDefaultDatabase("shop");
		p.parseScriptFromCode("insert into report.daily select * from orders o join crm.customers c on c.id = o.cid");
		// database and schema are the same: database.table
		assertEquals("[shop.orders, crm.customers]", p.getTablesRead().toString());
		SQLTable customers = p.getTablesRead().get(1);
		assertEquals("crm", customers.getDatabaseName());
		assertNull(customers.getSchemaName());
		assertEquals("customers", customers.getTableName());
		assertEquals("[report.daily]", p.getTablesWritten().toString());
		assertEquals("[shop.orders, crm.customers]", p.getAbsoluteTablesRead().toString());
	}

	@Test
	public void testSQLTablePartsWithoutDefaults() throws Exception {
		StrictSQLParser p = new StrictSQLParser();
		p.parseStatementFromCode("select * from orders o join app.items i on i.oid = o.id");
		assertEquals("[orders, app.items]", p.getTablesRead().toString());
		SQLTable orders = p.getTablesRead().get(0);
		assertNull(orders.getDatabaseName());
		assertNull(orders.getSchemaName());
		assertEquals("orders", orders.getTableName());
		SQLTable items = p.getTablesRead().get(1);
		assertNull(items.getDatabaseName());
		assertEquals("app", items.getSchemaName());
		// without defaults the unknown parts are left out
		assertEquals("[orders, app.items]", p.getAbsoluteTablesRead().toString());
	}

}
