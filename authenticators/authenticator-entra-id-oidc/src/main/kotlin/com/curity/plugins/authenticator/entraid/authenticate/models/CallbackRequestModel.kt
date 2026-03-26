package com.curity.plugins.authenticator.entraid.authenticate.models

import se.curity.identityserver.sdk.web.Request

/*
 * Reads the OIDC callback parameters from the query string
 */
class CallbackRequestModel(request: Request)
{
    val code: String? = request.getQueryParameterValues("code").firstOrNull()
    val state: String? = request.getQueryParameterValues("state").firstOrNull()
    val error: String? = request.getQueryParameterValues("error").firstOrNull()
    val errorDescription: String? = request.getQueryParameterValues("error_description").firstOrNull()
}
