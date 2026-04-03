package com.curity.plugins.authenticator.entraid.authenticate.handlers

import com.curity.plugins.authenticator.entraid.authenticate.models.AuthorizationRequestModel
import com.curity.plugins.authenticator.entraid.config.EntraIdOidcAuthenticatorPluginConfig
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import se.curity.identityserver.sdk.attribute.Attribute
import se.curity.identityserver.sdk.authentication.AuthenticationResult
import se.curity.identityserver.sdk.authentication.AuthenticatorRequestHandler
import se.curity.identityserver.sdk.http.RedirectStatusCode
import se.curity.identityserver.sdk.web.Request
import se.curity.identityserver.sdk.web.Response
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.*

/*
 * Starts the OIDC authorization flow by redirecting the user to the Entra ID authorization endpoint
 */
class AuthorizationRequestHandler(private val _config: EntraIdOidcAuthenticatorPluginConfig) :
    AuthenticatorRequestHandler<AuthorizationRequestModel>
{
    override fun preProcess(request: Request, response: Response): AuthorizationRequestModel =
        AuthorizationRequestModel(request)

    override fun get(requestModel: AuthorizationRequestModel, response: Response): Optional<AuthenticationResult>
    {
        startAuthorizationFlow()
        return Optional.empty()
    }

    override fun post(requestModel: AuthorizationRequestModel, response: Response): Optional<AuthenticationResult>
    {
        startAuthorizationFlow()
        return Optional.empty()
    }

    private fun startAuthorizationFlow()
    {
        val state = generateToken()
        val nonce = generateToken()

        _config.sessionManager.put(Attribute.of(SESSION_STATE_KEY, state))
        _config.sessionManager.put(Attribute.of(SESSION_NONCE_KEY, nonce))

        val callbackUri = callbackUrl()
        val tenantId = _config.getTenantId()

        val authorizationUrl = buildString {
            append("https://login.microsoftonline.com/$tenantId/oauth2/v2.0/authorize")
            append("?client_id=${encode(_config.getClientId())}")
            append("&response_type=code")
            append("&redirect_uri=${encode(callbackUri)}")
            append("&scope=${encode("openid profile email")}")
            append("&state=${encode(state)}")
            append("&nonce=${encode(nonce)}")
            append("&response_mode=query")
        }

        _logger.debug("Redirecting to Entra ID authorization endpoint for tenant '{}'", tenantId)
        throw _config.exceptionFactory.redirectException(authorizationUrl, RedirectStatusCode.MOVED_TEMPORARILY)
    }

    private fun callbackUrl(): String =
        "${_config.authenticatorInformationProvider.fullyQualifiedAuthenticationUri}/callback"

    private fun generateToken(): String
    {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)

    companion object
    {
        const val SESSION_STATE_KEY = "entra_oidc_state"
        const val SESSION_NONCE_KEY = "entra_oidc_nonce"

        private val _logger: Logger = LoggerFactory.getLogger(AuthorizationRequestHandler::class.java)
    }
}
