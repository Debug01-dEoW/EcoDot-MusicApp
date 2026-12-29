package com.example.ecodot.data.remote

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialJamCommitTest {

    @Test
    fun `buildCommitUpdatePayload uses REQUEST_TIME transform and exists precondition`() {
        val fields = JSONObject()
            .put(
                "memberUids",
                JSONObject().put(
                    "arrayValue",
                    JSONObject().put(
                        "values",
                        JSONArray()
                            .put(JSONObject().put("stringValue", "hostUid"))
                            .put(JSONObject().put("stringValue", "joinerUid"))
                    )
                )
            )
            .put(
                "memberUsernames",
                JSONObject().put(
                    "arrayValue",
                    JSONObject().put(
                        "values",
                        JSONArray()
                            .put(JSONObject().put("stringValue", "himanshu2712"))
                            .put(JSONObject().put("stringValue", "listener_axynqq"))
                    )
                )
            )
            .put(
                "invitedUids",
                JSONObject().put(
                    "arrayValue",
                    JSONObject().put("values", JSONArray())
                )
            )

        val payload = SocialBackendManager.buildCommitUpdatePayload(
            projectId = "ecodot-music-app",
            documentPath = "jamSessions/CRXTKV7W",
            fields = fields,
            updateMaskFieldPaths = listOf("memberUids", "memberUsernames", "invitedUids"),
            serverTimeFields = listOf("updatedAt"),
            requireExists = true
        )

        val writes = payload.getJSONArray("writes")
        assertEquals(1, writes.length())
        val write = writes.getJSONObject(0)

        val update = write.getJSONObject("update")
        assertEquals(
            "projects/ecodot-music-app/databases/(default)/documents/jamSessions/CRXTKV7W",
            update.getString("name")
        )
        assertTrue(update.getJSONObject("fields").has("memberUids"))
        assertFalse(update.getJSONObject("fields").has("updatedAt"))

        val maskPaths = write.getJSONObject("updateMask").getJSONArray("fieldPaths")
        assertEquals(3, maskPaths.length())
        assertEquals("memberUids", maskPaths.getString(0))
        assertEquals("memberUsernames", maskPaths.getString(1))
        assertEquals("invitedUids", maskPaths.getString(2))

        val transforms = write.getJSONArray("updateTransforms")
        assertEquals(1, transforms.length())
        val updatedAtTransform = transforms.getJSONObject(0)
        assertEquals("updatedAt", updatedAtTransform.getString("fieldPath"))
        assertEquals("REQUEST_TIME", updatedAtTransform.getString("setToServerValue"))

        assertTrue(write.getJSONObject("currentDocument").getBoolean("exists"))
    }

    @Test
    fun `buildCommitUpdatePayload omits currentDocument when requireExists is false`() {
        val payload = SocialBackendManager.buildCommitUpdatePayload(
            projectId = "ecodot-music-app",
            documentPath = "users/u1/private/details",
            fields = JSONObject().put("city", JSONObject().put("stringValue", "Vadodara")),
            updateMaskFieldPaths = listOf("city"),
            serverTimeFields = listOf("updatedAt"),
            requireExists = false
        )

        val write = payload.getJSONArray("writes").getJSONObject(0)
        assertFalse(write.has("currentDocument"))
        assertEquals("REQUEST_TIME", write.getJSONArray("updateTransforms").getJSONObject(0).getString("setToServerValue"))
    }

    @Test
    fun `extractFirestoreErrorMessage parses object and array REST error payloads`() {
        val objErr = """{"error":{"code":403,"message":"Missing or insufficient permissions.","status":"PERMISSION_DENIED"}}"""
        assertEquals("Missing or insufficient permissions.", SocialBackendManager.extractFirestoreErrorMessage(objErr))

        val arrErr = """[{"error":{"code":409,"message":"Document already exists.","status":"ABORTED"}}]"""
        assertEquals("Document already exists.", SocialBackendManager.extractFirestoreErrorMessage(arrErr))

        assertEquals("", SocialBackendManager.extractFirestoreErrorMessage("not json"))
        assertEquals("", SocialBackendManager.extractFirestoreErrorMessage(""))
    }
}
