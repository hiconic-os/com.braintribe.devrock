# Optional repository bootstrap expertise

`RepositoryBootstrapExpert.synchronize(File cacheRoot)` owns startup cache synchronization
for a repository. Return null on success or a modeled Reason on failure. The configuration
probing stage records failures on that repository using the established behavior. An
expert is selected through the backend's polymorphic factory registry. A missing expert
keeps legacy probing, change synchronization, filter derivation and purge behavior.
Offline, workspace, codebase and local repositories retain their existing skip semantics.

The native Pocidade expert uses its API cursor to mark metadata as invalid, preserving
payloads. In the default Wire, bootstrap opens the initial freshness scope and applies
its committed deltas. A Wire-owned, single-use handoff gives that scope to the first
repository operation, avoiding separate cursor and scope-opening requests. Later
independent operations still open their own scopes. Custom wiring without the handoff
retains the committed-changes-only bootstrap. The generic core has no Pocidade type
check. Registration is optional and the backend contract supplies a default null method
for older/custom implementations.

`PreparedArtifactDataResolver.configureCache` additionally accepts the established file
lock supplier through a compatible default overload. Cursor updates and metadata markers
use the same locks as ordinary cache writes.
