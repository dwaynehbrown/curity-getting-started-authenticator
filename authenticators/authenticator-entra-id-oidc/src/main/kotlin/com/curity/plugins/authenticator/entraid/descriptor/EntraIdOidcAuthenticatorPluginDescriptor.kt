package com.curity.plugins.authenticator.entraid.descriptor

import com.curity.plugins.authenticator.entraid.authenticate.handlers.AuthorizationRequestHandler
import com.curity.plugins.authenticator.entraid.authenticate.handlers.CallbackRequestHandler
import com.curity.plugins.authenticator.entraid.config.EntraIdOidcAuthenticatorPluginConfig
import se.curity.identityserver.sdk.authentication.AuthenticatorRequestHandler
import se.curity.identityserver.sdk.plugin.descriptor.AuthenticatorPluginDescriptor

class EntraIdOidcAuthenticatorPluginDescriptor :
    AuthenticatorPluginDescriptor<EntraIdOidcAuthenticatorPluginConfig>
{
    override fun getPluginImplementationType(): String = "entra-id-oidc"

    override fun getConfigurationType(): Class<out EntraIdOidcAuthenticatorPluginConfig> =
        EntraIdOidcAuthenticatorPluginConfig::class.java

    override fun getAuthenticationRequestHandlerTypes(): Map<String, Class<out AuthenticatorRequestHandler<*>>> =
        mapOf(
            "index" to AuthorizationRequestHandler::class.java,
            "callback" to CallbackRequestHandler::class.java
        )
}
