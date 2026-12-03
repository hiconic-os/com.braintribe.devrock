# Bulk enrichment downloads

Enrichment experts remain responsible for selecting parts, mandatory/optional flags and
result keys. BasicPartEnricher first runs all experts and collects their requirements.
Equal physical parts are downloaded once, then applied to every original enrichment,
including different keys and mandatory flags.

## Compatibility and roles

PartDownloadManager.openDownloadScope(OperationContext) and PartDownloadScope.downloadAll
are optional default methods. Existing managers/scopes keep working through individual
requests; legacy artifact identifiers are passed without appended part identities.
BasicPartDownloadManager carries the operation through its worker jobs and offers a
BulkPartResolver a synchronous first pass before enqueueing remaining requests on its
existing parallel round-robin path. Its supportsBulkParts capability check bypasses
the first pass entirely when the mixer has no bulk-capable delegates.
Enqueued/processing/processed events are emitted
once per deduplicated request, including fallback. Transfer progress events remain the
repository expert's responsibility.

The repository mixer implements BulkPartResolver and shares candidate availability
logic with its single-part path. It skips candidates known to be unavailable but never
jumps over an earlier ordinary candidate whose presence is unknown or available.
Consequently a mixture remains correct without introducing a second eager source-order
algorithm. A part hidden behind an unresolved ordinary prefix follows the existing
single path; it is not retroactively batched on that pass.

BulkArtifactDataResolver is an optional capability of a selected repository expert.
It receives CachePartTransfer objects containing the selected resolution and the
cache-owned destination. No target locks are held during planning. Its outcome map
uses the existing success-null Reason convention:

- missing transfer key: declined, use ordinary single resolution;
- present key with null: verified cache file published successfully;
- present key with Reason: transfer failed.

NotFound advances through normal repository fallback without re-requesting the failed
candidate in that operation. Other errors preserve the existing distinction between
known-available and unknown candidates. Terminal results are cached in the operation.
Mandatory and optional processing stays in BasicPartEnricher, independent of transport.

## Operation lifetime

The context now reaches PartEnricher, scopes and download jobs. Classpath resolution
opens a fresh operation, marks it as a transitive walk and uses that same state store
for traversal and final enrichment. A transitive resolver reuses an explicitly marked
walk operation; an unmarked caller starts an independent walk. Legacy entry points
remain independent. This allows the Pocidade transport to reuse Phase 1/2 inventories
rather than issuing another Prepare solely for final enrichment.

## Pocidade transport

Selected parts are balanced by expected size into up to five concurrent Bulk calls.
The endpoint's 256-entry/8-GiB limits can require additional waves. This limit applies
per bulk invocation; it is not a global connection quota across independent callers.
Transfers beyond the endpoint's individual size limit use the ordinary Maven stream.
Already verified cache targets skip transfer. Buffered descriptors can be installed
without another network call.

Captures acquire the existing mc write lock with tryLock only when opening the output.
A busy or already satisfied target consumes/discards its stream. Selected manifest,
receipt SHA-256 and size are checked before atomic publication. Successful parts survive
other entries failing. All owned locks are released before waiting for discarded
captures' concurrent producers; this prevents crossed batches waiting on each other.

Communication/integrity failures retry only the unconfirmed eligible subset, with fresh
capture IDs, at most three attempts and a 150-second retry window. That window controls
retries, not an independent hard timeout for an in-flight HTTP call. Permanent Reasons
such as Forbidden and NotFound are not retried. A lost overall response has no trusted
final receipts, so its unconfirmed entries may need retransmission.
