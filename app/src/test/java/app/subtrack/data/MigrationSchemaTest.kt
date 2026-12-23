package app.subtrack.data

import app.subtrack.data.db.Migrations
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM guard for Migration(1, 2): the SQL it executes must equal what Room generated for schema version 2
 * (exported to app/schemas), and the version 1 tables must be untouched. Room validates the schema when the database
 * is opened, so a mismatch would crash real users after the update.
 */
class MigrationSchemaTest {

    private fun schema(version: Int): JsonObject {
        val file = listOf("schemas", "app/schemas").map { File("$it/app.subtrack.data.db.AppDatabase/$version.json") }
            .first { it.exists() }
        return Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
    }

    private fun entities(db: JsonObject): Map<String, JsonObject> =
        db["entities"]!!.jsonArray.map { it.jsonObject }.associateBy { it["tableName"]!!.jsonPrimitive.content }

    private fun JsonObject.createSql(): String = this["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", this["tableName"]!!.jsonPrimitive.content)

    private fun JsonObject.indexSql(): List<String> =
        (this["indices"] as JsonArray).map { it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", this["tableName"]!!.jsonPrimitive.content) }

    @Test
    fun version2_schema_is_exported_with_version_2() {
        assertEquals(2, schema(2)["version"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun migration_sql_matches_exported_transactions_schema() {
        val tx = entities(schema(2)).getValue("transactions")
        val expected = listOf(tx.createSql()) + tx.indexSql()
        assertEquals(expected, Migrations.SQL_1_2)
    }

    @Test
    fun version1_tables_are_unchanged_in_version2() {
        val v1 = entities(schema(1))
        val v2 = entities(schema(2))
        assertTrue(v1.isNotEmpty())
        for ((name, entity) in v1) {
            val other = v2.getValue(name)
            assertEquals("createSql of $name", entity.createSql(), other.createSql())
            assertEquals("indices of $name", entity.indexSql(), other.indexSql())
        }
        assertEquals(v1.keys + "transactions", v2.keys)
    }

    // ---------------------------------------------------------------- Migration(2, 3)

    @Test
    fun version3_schema_is_exported_with_version_3() {
        assertEquals(3, schema(3)["version"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun migration_2_3_adds_exactly_the_needsAmount_column_of_schema_3() {
        val v2 = entities(schema(2)).getValue("transactions")
        val v3 = entities(schema(3)).getValue("transactions")
        val alter = Migrations.SQL_2_3.single()
        val prefix = "ALTER TABLE `transactions` ADD COLUMN "
        assertTrue(alter.startsWith(prefix))
        val columnDef = alter.removePrefix(prefix)
        // Room appends the new column at the end of CREATE TABLE, exactly as ALTER TABLE ADD COLUMN does
        assertEquals(v2.createSql().removeSuffix(")") + ", " + columnDef + ")", v3.createSql())
        assertEquals(v2.indexSql(), v3.indexSql())
    }

    @Test
    fun needsAmount_default_is_zero_not_null() {
        val v3 = entities(schema(3)).getValue("transactions")
        val column = v3["fields"]!!.jsonArray.map { it.jsonObject }.first { it["columnName"]!!.jsonPrimitive.content == "needsAmount" }
        assertEquals("INTEGER", column["affinity"]!!.jsonPrimitive.content)
        assertEquals("true", column["notNull"]!!.jsonPrimitive.content)
        assertEquals("0", column["defaultValue"]!!.jsonPrimitive.content)
    }

    @Test
    fun other_tables_are_unchanged_in_version3() {
        val v2 = entities(schema(2))
        val v3 = entities(schema(3))
        assertEquals(v2.keys, v3.keys)
        for ((name, entity) in v2) {
            if (name == "transactions") continue
            assertEquals("createSql of $name", entity.createSql(), v3.getValue(name).createSql())
            assertEquals("indices of $name", entity.indexSql(), v3.getValue(name).indexSql())
        }
    }

    // ---------------------------------------------------------------- Migration(3, 4)

    @Test
    fun version4_schema_is_exported_with_version_4() {
        assertEquals(4, schema(4)["version"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun migration_3_4_adds_exactly_the_new_transaction_columns_of_schema_4() {
        val v3 = entities(schema(3)).getValue("transactions")
        val v4 = entities(schema(4)).getValue("transactions")
        val prefix = "ALTER TABLE `transactions` ADD COLUMN "
        val alters = Migrations.SQL_3_4.filter { it.startsWith(prefix) }
        assertEquals(3, alters.size)
        val defs = alters.map { it.removePrefix(prefix) }
        assertEquals(v3.createSql().removeSuffix(")") + ", " + defs.joinToString(", ") + ")", v4.createSql())
        assertEquals(v3.indexSql(), v4.indexSql())
    }

    @Test
    fun migration_3_4_creates_the_amount_rules_table_of_schema_4() {
        val rules = entities(schema(4)).getValue("amount_rules")
        val expected = listOf(rules.createSql()) + rules.indexSql()
        val actual = Migrations.SQL_3_4.filterNot { it.startsWith("ALTER TABLE") }
        assertEquals(expected, actual)
    }

    @Test
    fun migration_3_4_is_never_destructive() {
        for (sql in Migrations.SQL_3_4) {
            val upper = sql.uppercase()
            assertTrue(sql, !upper.contains("DROP ") && !upper.contains("DELETE ") && !upper.contains("REPLACE INTO"))
        }
    }

    @Test
    fun new_transaction_columns_have_safe_defaults() {
        val v4 = entities(schema(4)).getValue("transactions")
        val cols = v4["fields"]!!.jsonArray.map { it.jsonObject }.associateBy { it["columnName"]!!.jsonPrimitive.content }
        assertEquals("false", cols.getValue("sourceChannel")["notNull"]!!.jsonPrimitive.content)
        assertEquals("false", cols.getValue("shapeHash")["notNull"]!!.jsonPrimitive.content)
        assertEquals("true", cols.getValue("amountSource")["notNull"]!!.jsonPrimitive.content)
        assertEquals("'PARSED'", cols.getValue("amountSource")["defaultValue"]!!.jsonPrimitive.content)
    }

    @Test
    fun other_tables_are_unchanged_in_version4() {
        val v3 = entities(schema(3))
        val v4 = entities(schema(4))
        assertEquals(v3.keys + "amount_rules", v4.keys)
        for ((name, entity) in v3) {
            if (name == "transactions") continue
            assertEquals("createSql of $name", entity.createSql(), v4.getValue(name).createSql())
            assertEquals("indices of $name", entity.indexSql(), v4.getValue(name).indexSql())
        }
    }

    @Test
    fun amount_rules_has_the_unique_rule_index() {
        val rules = entities(schema(4)).getValue("amount_rules")
        val index = (rules["indices"] as JsonArray).map { it.jsonObject }.single()
        assertEquals("true", index["unique"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("kind", "sourcePackage", "merchantKey", "shapeHash"),
            index["columnNames"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    // ---------------------------------------------------------------- Migration(4, 5)

    @Test
    fun version5_schema_is_exported_with_version_5() {
        assertEquals(5, schema(5)["version"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun migration_4_5_creates_exactly_the_new_tables_of_schema_5() {
        val v5 = entities(schema(5))
        val expected = listOf("people", "splits", "split_shares", "settlements")
            .flatMap { name -> v5.getValue(name).let { listOf(it.createSql()) + it.indexSql() } }
        assertEquals(expected, Migrations.SQL_4_5)
    }

    @Test
    fun existing_tables_are_unchanged_in_version5() {
        val v4 = entities(schema(4))
        val v5 = entities(schema(5))
        assertEquals(v4.keys + setOf("people", "splits", "split_shares", "settlements"), v5.keys)
        for ((name, entity) in v4) {
            assertEquals("createSql of $name", entity.createSql(), v5.getValue(name).createSql())
            assertEquals("indices of $name", entity.indexSql(), v5.getValue(name).indexSql())
        }
    }
}
