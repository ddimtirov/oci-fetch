package oci

import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom

/**
 * Extracts the URL of the next OCI API page from the `Link` header of a response,
 * following the [OCI Distribution Spec pagination](https://github.com/opencontainers/distribution-spec/blob/main/spec.md#pagination) convention.
 *
 * The `Link` header may contain a relative or absolute URL pointing to the next page of results.
 * This function normalises the URL into an absolute `https` URL using the following rules:
 * - **Absolute URL** (`https://…` or `http://…`) — returned as-is.
 * - **Absolute path** (`/v2/…`) — prepended with `https://<registry>`.
 * - **Relative `v2/` path** (`v2/…`) — prepended with `https://<registry>/`.
 * - **Query-only** (`?key=value`) — appended to `https://<registry>/v2/<v2endpoint>`.
 *
 * Returns `null` when the response contains no `Link` header with `rel="next"`.
 *
 * @param registry The registry host, e.g. `"registry.example.com"`.
 * @param v2endpoint The endpoint path after `/v2/`, e.g. `"library/alpine/tags/list"`.
 * @return The absolute URL of the next page, or `null` if there is no next page.
 * @throws IllegalStateException if the `Link` header contains an unsupported URL format.
 */
fun HttpResponse.nextPageUrl(
    registry: String,
    v2endpoint: String
): String? {
    val linkHeaders = this.headers.getAll(HttpHeaders.Link) ?: return null
    val linkUrl = linkHeaders
        .flatMap { linkHeader -> linkHeader.split(',') }
        .mapNotNull { linkHeader ->
            val segments = linkHeader.split(';').map(String::trim)
            val link = segments.first().trim()
            val params = segments.drop(1)

            val isNextRel = params
                .map { it.split('=', limit = 2) }
                .filter { it.size > 1 }
                .filter { (key, _) -> key.trim().equals("rel", ignoreCase = true) }
                .any { (_, value) -> value.split(Regex("""[\s"]+""")).any { it.equals("next", ignoreCase = true) } }
            if (!isNextRel) return@mapNotNull null

            val isValidLink = link.startsWith("<") && link.endsWith(">")
            if (isValidLink) link.removePrefix("<").removeSuffix(">") else null
        }.firstOrNull() ?: return null

    return resolveLinkUrl(linkUrl, registry, v2endpoint) ?: resolveFallbackUrl(this.call.request.url, linkUrl, registry)
}

private fun resolveLinkUrl(
    linkUrl: String,
    registry: String,
    v2endpoint: String
): String? =
    when {
        linkUrl.startsWith("https://") || linkUrl.startsWith("http://") -> linkUrl
        linkUrl.startsWith("/") -> "https://$registry$linkUrl"
        linkUrl.startsWith("v2/") -> "https://$registry/$linkUrl"
        linkUrl.startsWith("?") -> "https://$registry/v2/$v2endpoint$linkUrl"
        else -> null
    }

private fun resolveFallbackUrl(
    requestUrl: Url,
    linkUrl: String,
    registry: String
): String? {
    val guessUrl = runCatching {
        URLBuilder()
            .takeFrom(requestUrl)
            .takeFrom(linkUrl)
            .build()
    }.getOrNull()

    val saneGuess = guessUrl?.encodedPath?.startsWith("/v2/") == true
    return if (saneGuess) "$guessUrl" else "https://$registry/v2/$linkUrl"
}
