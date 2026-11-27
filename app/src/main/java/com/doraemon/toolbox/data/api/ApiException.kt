package com.doraemon.toolbox.data.api

/**
 * A backend error envelope, or -1 for a transport/format failure.
 * `code` mirrors the HTTP status used by the backend.
 */
class ApiException(val code: Int, message: String) : Exception(message)