package com.example.refundagent.eval

import org.yaml.snakeyaml.Yaml
import java.io.InputStream

data class TestCase(
    val id: String,
    val input: String,
    val expectedTool: String?,
    val expectedParams: Map<String, String>,
    val category: String,
)

object TestCaseLoader {

    @Suppress("UNCHECKED_CAST")
    fun load(stream: InputStream): List<TestCase> {
        val raw = Yaml().load<List<Map<String, Any?>>>(stream)
        return raw.map { row ->
            TestCase(
                id = row["id"] as String,
                input = row["input"] as String,
                expectedTool = row["expected_tool"] as String?,
                expectedParams = (row["expected_params"] as? Map<String, Any?>)
                    ?.mapValues { it.value.toString() }
                    ?: emptyMap(),
                category = row["category"] as String,
            )
        }
    }

    fun loadFromClasspath(resourcePath: String): List<TestCase> {
        val stream = requireNotNull(javaClass.classLoader.getResourceAsStream(resourcePath)) {
            "テストケースファイルが見つかりません: $resourcePath"
        }
        return stream.use { load(it) }
    }
}
