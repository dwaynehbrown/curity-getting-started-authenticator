package com.curity.plugins.authenticator.entraid.authenticate.handlers

import com.curity.plugins.authenticator.entraid.authenticate.handlers.AuthorizationRequestHandler.Companion.SESSION_STATE_KEY
import com.curity.plugins.authenticator.entraid.authenticate.models.CallbackRequestModel
import com.curity.plugins.authenticator.entraid.config.EntraIdOidcAuthenticatorPluginConfig
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import se.curity.identityserver.sdk.authentication.AuthenticationResult
import se.curity.identityserver.sdk.authentication.AuthenticatorRequestHandler
import se.curity.identityserver.sdk.errors.ErrorCode
import se.curity.identityserver.sdk.web.Request
import se.curity.identityserver.sdk.web.Response
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.*

/*
 * Handles the OIDC authorization code callback from Entra ID, exchanges the code for tokens,
 * and extracts the authenticated subject from the ID token
 */
class CallbackRequestHandler(private val _config: EntraIdOidcAuthenticatorPluginConfig) :
    AuthenticatorRequestHandler<CallbackRequestModel>
{
    private val _httpClient: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override fun preProcess(request: Request, response: Response): CallbackRequestModel =
        CallbackRequestModel(request)

    override fun get(requestModel: CallbackRequestModel, response: Response): Optional<AuthenticationResult>
    {
        // Handle errors returned by Entra ID (e.g. user denied consent)
        val error = requestModel.error
        if (error != null)
        {
            val description = requestModel.errorDescription ?: "no description"
            _logger.warn("Entra ID returned an error callback: {} — {}", error, description)
            throw _config.exceptionFactory.badRequestException(
                ErrorCode.ACCESS_DENIED,
                "Entra ID authorization failed: $error ($description)"
            )
        }

        // Require authorization code and state
        val code = requestModel.code
            ?: throw _config.exceptionFactory.badRequestException(
                ErrorCode.MISSING_PARAMETERS, "Missing 'code' in authorization callback"
            )

        val returnedState = requestModel.state
            ?: throw _config.exceptionFactory.badRequestException(
                ErrorCode.MISSING_PARAMETERS, "Missing 'state' in authorization callback"
            )

        // Verify state to prevent CSRF attacks
        val savedState = _config.sessionManager.get(SESSION_STATE_KEY)?.attributeValue?.value as? String
            ?: throw _config.exceptionFactory.badRequestException(
                ErrorCode.MISSING_PARAMETERS, "No OIDC state found in session; possible replay or expired session"
            )

        if (returnedState != savedState)
        {
            _logger.warn("OIDC state mismatch — possible CSRF attempt")
            throw _config.exceptionFactory.badRequestException(
                ErrorCode.INVALID_INPUT, "State parameter mismatch"
            )
        }

        // Exchange the authorization code for tokens
        val callbackUri = "${_config.authenticatorInformationProvider.fullyQualifiedAuthenticationUri}/callback"
        val tokenResponse = exchangeCodeForTokens(code, callbackUri)

        val idToken = tokenResponse["id_token"]
            ?: throw _config.exceptionFactory.badRequestException(
                ErrorCode.MISSING_PARAMETERS, "Token endpoint response did not include an id_token"
            )

        // Extract subject from ID token claims
        val claims = parseJwtPayload(idToken)
        _logger.debug("ID token claims: {}", claims.keys)

        // Prefer the stable 'oid' (Entra object ID) over 'sub' which can vary across apps
        val subject = claims["oid"] ?: claims["sub"]
            ?: throw _config.exceptionFactory.badRequestException(
                ErrorCode.MISSING_PARAMETERS, "ID token contains no 'oid' or 'sub' claim"
            )

        _logger.debug("Successfully authenticated Entra ID subject '{}'", subject)
        return Optional.of(AuthenticationResult(subject))
    }

    override fun post(requestModel: CallbackRequestModel, response: Response): Optional<AuthenticationResult> =
        get(requestModel, response)

    private fun exchangeCodeForTokens(code: String, redirectUri: String): Map<String, String>
    {
        val tenantId = _config.getTenantId()
        val tokenEndpoint = "https://login.microsoftonline.com/$tenantId/oauth2/v2.0/token"

        val formBody = buildString {
            append("grant_type=authorization_code")
            append("&code=${encode(code)}")
            append("&client_id=${encode(_config.getClientId())}")
            append("&client_secret=${encode(_config.getClientSecret())}")
            append("&redirect_uri=${encode(redirectUri)}")
        }

        val request = HttpRequest.newBuilder()
            .uri(URI.create(tokenEndpoint))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(formBody))
            .build()

        val response = _httpClient.send(request, HttpResponse.BodyHandlers.ofString())

        if (response.statusCode() != 200)
        {
            _logger.warn("Token endpoint returned status {}: {}", response.statusCode(), response.body())
            throw _config.exceptionFactory.badRequestException(
                ErrorCode.INVALID_INPUT,
                "Token exchange failed with status ${response.statusCode()}"
            )
        }

        return parseJsonStringValues(response.body())
    }

    /*
     * Decodes the base64url-encoded JWT payload and extracts string-valued claims.
     * Non-string claims (numbers, booleans, arrays) are intentionally skipped.
     */
    private fun parseJwtPayload(jwt: String): Map<String, String>
    {
        val parts = jwt.split(".")
        if (parts.size < 2) return emptyMap()

        val padding = (4 - parts[1].length % 4) % 4
        val paddedPayload = parts[1] + "=".repeat(padding)

        return try
        {
            val payloadJson = String(Base64.getUrlDecoder().decode(paddedPayload), StandardCharsets.UTF_8)
            parseJsonStringValues(payloadJson)
        }
        catch (e: Exception)
        {
            _logger.warn("Failed to decode JWT payload", e)
            emptyMap()
        }
    }

    /*
     * Extracts "key": "value" pairs from a JSON string without requiring an external library.
     * Sufficient for reading string claims from trusted OIDC token responses.
     */
    private fun parseJsonStringValues(json: String): Map<String, String>
    {
        val result = mutableMapOf<String, String>()
        val pattern = Regex(""""([^"]+)"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        for (match in pattern.findAll(json))
        {
            val key = match.groupValues[1]
            val value = match.groupValues[2]
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\/", "/")
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t")
            result[key] = value
        }
        return result
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)

    companion object
    {
        private val _logger: Logger = LoggerFactory.getLogger(CallbackRequestHandler::class.java)
    }
}
