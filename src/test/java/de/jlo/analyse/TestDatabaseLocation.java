package de.jlo.analyse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import de.jlo.analyse.sql.SQLTable;

public class TestDatabaseLocation {

	@Test
	public void testCreateTableFromSQLTable() {
		DatabaseLocation pg = new DatabaseLocation("pghost", "dwh", "public");
		// database of the statement
		DatabaseTable t = pg.createTable(new SQLTable("archive", "core", "orders"));
		assertEquals("pghost", t.getDatabaseHost());
		assertEquals("archive", t.getDatabaseName());
		assertEquals("core.orders", t.getTableName());
		// without database: the database of the location
		t = pg.createTable(new SQLTable(null, "core", "orders"));
		assertEquals("dwh", t.getDatabaseName());
		assertEquals("core.orders", t.getTableName());
		t = pg.createTable(new SQLTable(null, null, "orders"));
		assertEquals("dwh", t.getDatabaseName());
		assertEquals("orders", t.getTableName());
	}

	@Test
	public void testCreateTableFromSQLTableMysql() {
		DatabaseLocation my = DatabaseLocation.withSchemaIsDatabase("myhost", "shop");
		DatabaseTable t = my.createTable(SQLTable.parse("crm.customers", true, "shop"));
		assertEquals("crm", t.getDatabaseName());
		assertEquals("customers", t.getTableName());
		t = my.createTable(SQLTable.parse("orders", true, "shop"));
		assertEquals("shop", t.getDatabaseName());
		assertEquals("orders", t.getTableName());
	}

	@Test
	public void testCreateTableFromSQLTableLegacy() {
		// without database type the database stays part of the name
		DatabaseLocation legacy = DatabaseLocation.legacy("host1", "db1");
		DatabaseTable t = legacy.createTable(SQLTable.parse("db1.orders", false, null));
		assertEquals("host1", t.getDatabaseHost());
		assertNull(t.getDatabaseName());
		assertEquals("db1.orders", t.getTableName());
	}

}
