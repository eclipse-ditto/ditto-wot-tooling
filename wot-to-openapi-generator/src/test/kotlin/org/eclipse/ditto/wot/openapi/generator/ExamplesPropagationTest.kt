/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.ditto.wot.openapi.generator

import com.fasterxml.jackson.databind.JsonNode
import io.swagger.v3.core.util.Yaml31
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.SpecVersion
import org.eclipse.ditto.json.JsonObject
import org.eclipse.ditto.wot.model.Property
import org.eclipse.ditto.wot.model.ThingModel
import org.eclipse.ditto.wot.openapi.generator.thing.AttributeSchemaResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExamplesPropagationTest {

    @Test
    fun `string examples are propagated next to the pattern`() {
        val schema = generatedSchema("""{"type": "string", "pattern": "^[a-z]+:[0-9]+$", "examples": ["sensor:1", "sensor:2"]}""")

        assertEquals("""["sensor:1","sensor:2"]""", schema["examples"].toString())
        assertEquals("^[a-z]+:[0-9]+$", schema["pattern"].asText())
    }

    @Test
    fun `numeric and boolean examples keep their type`() {
        assertEquals("[5]", generatedSchema("""{"type": "integer", "examples": [5]}""")["examples"].toString())
        assertEquals("[21.5]", generatedSchema("""{"type": "number", "examples": [21.5]}""")["examples"].toString())
        assertEquals("[false]", generatedSchema("""{"type": "boolean", "examples": [false]}""")["examples"].toString())
    }

    @Test
    fun `object examples are propagated for the object and its fields`() {
        val schema = generatedSchema(
            """
            {
              "type": "object",
              "properties": {"id": {"type": "string", "examples": ["a"]}},
              "examples": [{"id": "b"}]
            }
            """
        )

        assertEquals("""[{"id":"b"}]""", schema["examples"].toString())
        assertEquals("""["a"]""", schema["properties"]["id"]["examples"].toString())
    }

    @Test
    fun `array examples are propagated for the array and its items`() {
        val schema = generatedSchema(
            """{"type": "array", "items": {"type": "string", "examples": ["a"]}, "examples": [["b", "c"]]}"""
        )

        assertEquals("""[["b","c"]]""", schema["examples"].toString())
        assertEquals("""["a"]""", schema["items"]["examples"].toString())
    }

    @Test
    fun `absent, empty and malformed examples are omitted`() {
        listOf("", """, "examples": []""", """, "examples": "a"""", """, "examples": null""").forEach { examples ->
            assertTrue(generatedSchema("""{"type": "string"$examples}""").path("examples").isMissingNode, examples)
        }
    }

    @Test
    fun `examples of another type than the schema are omitted`() {
        assertEquals("""["a"]""", generatedSchema("""{"type": "string", "examples": [1, "a", null]}""")["examples"].toString())
        assertEquals("[2]", generatedSchema("""{"type": "integer", "examples": ["1", 2]}""")["examples"].toString())
    }

    @Test
    fun `examples of attributes and their nested fields are propagated`() {
        val openAPI = OpenAPI(SpecVersion.V31).components(Components())
        val model = ThingModel.fromJson(
            JsonObject.of(
                """
                {
                  "@context": "https://www.w3.org/2022/wot/td/v1.1",
                  "@type": "tm:ThingModel",
                  "title": "TestModel",
                  "properties": {
                    "parentId": {"type": "string", "examples": ["parent:1"]},
                    "location": {
                      "type": "object",
                      "properties": {"roomId": {"type": "string", "examples": ["room:1"]}}
                    },
                    "tags": {"type": "array", "items": {"type": "string", "examples": ["tag"]}}
                  }
                }
                """.trimIndent()
            )
        )

        AttributeSchemaResolver.provideAttributesSchema(model, openAPI)

        val schemas = openAPI.components.schemas
        assertEquals(listOf("parent:1"), schemas["attribute_parentId"]?.examples)
        assertEquals(listOf("room:1"), schemas["attribute_location_roomId"]?.examples)
        assertEquals(listOf("tag"), schemas["attribute_tags"]?.items?.examples)
    }

    private fun generatedSchema(property: String): JsonNode {
        val openAPI = OpenAPI(SpecVersion.V31).components(Components())
        val schema = Utils.asOpenApiSchema(Property.fromJson("test", JsonObject.of(property.trim())), null, "property", openAPI)
        val resolved = schema?.`$ref`?.let { openAPI.components.schemas[it.substringAfterLast("/")] } ?: schema
        return Yaml31.mapper().readTree(Yaml31.mapper().writeValueAsString(resolved))
    }
}
