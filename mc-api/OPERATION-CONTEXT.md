# Explicit operation context

`OperationContext` is a thread-independent carrier for resolver operations. It combines
immutable, path-specific `AttributeContext` attributes with an operation-owned,
concurrent `OperationStates` store. No thread-local binding is required to access it.

```java
OperationContext operation = OperationContext.create();
OperationContext branch = operation.derive(attributes -> attributes.set(MyAttribute.class, value));
// branch.states() == operation.states()
var state = branch.states().acquire(myTypedKey, MyThreadSafeState::new);
```

Keep a stable `OperationStates.Key<T>` on the component/binding that owns the state.
Keys have identity semantics: two configured repository instances do not accidentally
share state because their aliases or implementation classes happen to be equal.
`acquire` publishes a single instance per key and operation. Factories must be short,
non-null-producing and must not recursively acquire state. The acquired object is
responsible for synchronizing its own operations; safe acquisition does not make its
contents thread-safe.

`derive` keeps the store. `newOperation` preserves attributes but creates a fresh store.
`create()` always starts fresh; there is no mutable global empty context. Values held
in immutable attribute bindings are not automatically immutable themselves.

## Resolver contracts and compatibility

Dependency, version, compiled/declared artifact, part and metadata resolver contracts
have overloads accepting this carrier. Transitive and classpath entry points also
accept it. Existing signatures and functional-interface implementations remain valid;
interface defaults delegate to legacy implementations. Such third-party implementations
need to override the new overload to forward the context internally. The normal Java
mc implementation forwards it through dependency caches, compilation, parent/import
resolution, relocations, the repository mixer and snapshot metadata accesses.

Contextless mc entry methods start a fresh operation. Related explicit calls can share
one carrier to reuse results. Dependency, descriptor and compiled caches are operation-
owned so a result from an earlier operation cannot suppress a new freshness check.
The compiled cache retains its optional update predicate within an operation.
Filesystem cache contents and ordinary repository update policies remain in use.

Each unmarked transitive walker invocation opens a fresh operation inheriting its caller's
attributes and adds `TransitiveWalkAttribute`. Classpath resolution can supply an already
marked walk operation to retain the same store for traversal and final enrichment.
Independent legacy/unmarked walks never share prefill/freshness state, even when called
with the same outer carrier. Worker tasks
capture the explicit operation as a normal reference. The existing dynamic attribute
transfer for unrelated infrastructure such as event broadcasting remains in place.

`BasicDependencyResolver` derives `DependencyResolutionAttribute` when requesting
versions. This preserves the original version expression through candidate metadata
queries before the local version choice. It does not mutate the caller's attributes.

## Optional repository preparation

A repository expert can inspect `TransitiveWalkAttribute` and acquire its private
preparation state from `operation.states()`. Ordinary repositories use the default
methods and need not understand this capability. Selection, artifact/part filters,
dominance and fallback remain owned by the mixer. No graph-path chain or thread-local
flag is used to infer transitive intent.

Pocidade uses this facility to keep observed descriptors, inventories, successfully
staged POM identities and seed bookkeeping per operation. One preparation is executed
at a time per repository binding and operation; concurrent branches reuse its results.
A missing/unobserved entry can cause another preparation. Metadata range requests can
prepare using the original range before version selection. The remote graph is
speculative; normal local selection remains authoritative.

Without transitive intent, Pocidade performs ordinary per-file requests, not graph
preparation. Metadata is revalidated without legacy artifact-index probing, including
snapshot metadata. Exact POM requests and part inventory queries also avoid graph
preparation. Final enrichment now offers selected payloads to optional bulk transports; see
`BULK-DOWNLOADS.md` for selection, fallback and transfer contracts.

Classpath walks additionally expose `ClasspathWalkAttribute` containing their
`ClasspathResolutionContext`. Repository prefill experts can use its scope and walk
kind to avoid speculating over an unrestricted transitive graph. This is an optional
hint: local predicates remain authoritative, and callers supplying only a transitive
context retain their previous behavior. The hint travels with derived contexts and
shared operation state, including final enrichment and asynchronous branches.

## Optional timing

`OperationTiming.Attribute` accepts a caller-owned `Consumer<OperationTiming.Sample>`.
It follows the explicit context into derived operations and workers, without a global
listener or dynamic thread-local context. Omitted listeners use a no-op span. Listener
runtime failures cannot change the resolver outcome. The listener must be thread-safe
and should retain samples only for the duration of its diagnostic operation.

Samples carry monotonic start/end times, thread identity and thread CPU duration when
supported/enabled by the JVM. CPU sampling does not enable JVM CPU monitoring itself.
Spans close on exceptional paths too. A span must open and close on the same thread;
cross-thread work creates its own spans using the explicit operation reference.

Timing boundaries cover POM parsing, inclusive compilation, part acquisition and
metadata installation/parsing. Repository clients can add transport/capture boundaries.
Compilation includes input acquisition and recursive parent/BOM compilation: its
inclusive elapsed time is not pure compilation cost. Nested or parallel span durations
must never simply be added as a wall-time total. Merge intervals and explicitly account
for overlaps, especially filesystem writes inside streaming RPC calls.
