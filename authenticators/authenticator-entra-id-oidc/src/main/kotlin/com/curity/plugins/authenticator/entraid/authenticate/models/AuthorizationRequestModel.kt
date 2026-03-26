package com.curity.plugins.authenticator.entraid.authenticate.models

import se.curity.identityserver.sdk.web.Request

/*
 * No special model data needed — the authorization handler just builds a redirect URL
 */
class AuthorizationRequestModel(@Suppress("UNUSED_PARAMETER") request: Request)
