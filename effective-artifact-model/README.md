# Effective artifact descriptor model

`com.braintribe.devrock:effective-artifact-model#2.0` defines the detached, typed
resolver descriptor shared by repository servers and future MC clients. It is not a
replacement for the published POM and has no Resource, storage locator, parent,
property-expression or BOM object graph.

`EffectiveArtifact` carries its typed artifact address, packaging/archetype, effective
dependencies and global exclusions/dominants/redirects.
The `selector` property references `EffectiveDependencySelector`, a subtype of
`EffectiveArtifactAddress` containing scope and classifier/type in addition to the
coordinate. The dependency itself retains
optional/version-negotiable flags, exclusions, tags, part assignments and ordered
processing instructions. Optional dependencies and ordinary dependency ranges remain
present. The reserved managed-dependency section is not populated by the standard
server projection: management has already been applied to the actual dependencies.

Stability is part inventory information, not descriptor content. The producer checks
parent/import links throughout their compilation closure; ordinary dependency ranges
remain in the descriptor. Reuploads still require cache invalidation.

The codec artifact supplies YAML shortcuts, conversion from MC and semantic hashing.
All entities use normal model reflection and generated model-declaration descriptors.
Build with `hc install`; Eclipse project/container/build descriptors are included.

Licensed under Apache License 2.0, like the surrounding Devrock group.
