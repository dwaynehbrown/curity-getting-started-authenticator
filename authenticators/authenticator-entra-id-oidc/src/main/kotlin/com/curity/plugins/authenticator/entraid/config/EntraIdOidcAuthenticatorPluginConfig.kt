package com.curity.plugins.authenticator.entraid.config

import se.curity.identityserver.sdk.config.Configuration
import se.curity.identityserver.sdk.config.annotation.Description
import se.curity.identityserver.sdk.service.ExceptionFactory
import se.curity.identityserver.sdk.service.SessionManager
import se.curity.identityserver.sdk.service.authentication.AuthenticatorInformationProvider

@Description("Authenticates users via Microsoft Entra ID (Azure AD) using OIDC")
interface EntraIdOidcAuthenticatorPluginConfig : Configuration
{
    @Description("The Application (client) ID from your Azure app registration")
    fun getClientId(): String

    @Description("A client secret from your Azure app registration credentials")
    fun getClientSecret(): String

    @Description("Your Azure tenant ID, or 'common' (multi-tenant), 'organizations', or 'consumers'")
    fun getTenantId(): String

    val sessionManager: SessionManager
    val authenticatorInformationProvider: AuthenticatorInformationProvider
    val exceptionFactory: ExceptionFactory
}
