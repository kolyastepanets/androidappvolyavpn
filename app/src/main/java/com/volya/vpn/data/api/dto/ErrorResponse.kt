package com.volya.vpn.data.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Error body returned by the Rails API on a failed request, e.g. a 422 signup:
 * `{ "message": "Sign up failed.", "errors": ["Email has already been taken"] }`.
 */
@JsonClass(generateAdapter = true)
data class ErrorResponse(
    @Json(name = "message") val message: String? = null,
    @Json(name = "errors") val errors: List<String>? = null
)
