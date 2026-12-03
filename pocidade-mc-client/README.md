# Pocidade MC client

MC implementation of the extended Maven repository contract, configured through
`ResolvingMavenHttpRepository`. It handles freshness scopes and change cursors,
transitive descriptor preparation, verified local-cache placement and bulk part
transfers. Standard MC wiring includes the adapter; ordinary Maven repositories
retain their existing behavior.

The API and Maven URLs are explicit. Credentials stay on the configured API
origin. Callers may inject a modeled evaluator. Download events, filesystem locks,
checksums and partial retries remain integrated with the normal MC contracts.

Build after `extended-maven-api-model`, `effective-artifact-codec`, `mc-core` and
`repository-configuration-model`. No dependency on Pocidade server, administration
or persistence modules is required.
