# Effective descriptor codec

Build order: `effective-artifact-model`, `effective-artifact-codec`, then
`effective-artifact-codec-test`. Use `hc install` for each and `hc test` in the test
artifact. The codec uses the generic YAML marshaller's optional scalar formatter
extension, alongside its existing scalar parser option.

Example:

```yaml
artifact: "com.example:app#1.0.7"
dependencies:
  - "com.example:api#[1.0,1.1)"
  - "org.example:driver#2.4/tests:jar@runtime"
  - selector: "com.example:assets#1.2@runtime"
    optional: true
    exclusions:
      - "legacy:bridge"
    processingInstructions:
      - target: custom
        data: "some value"
```

The scalar dependency grammar is
`groupId:artifactId#versionExpression[/[classifier:]type][@scope]`.
Normal scope/type defaults are compile/jar. `EffectiveDependencySelector` extends the
artifact address with scope/type/classifier. A simple dependency is itself a scalar;
when exclusions or other additions require object form, its `selector` remains a
scalar. Unsupported selector values fall back losslessly to a structured selector. Formatter selection is per value, not
per entity type: exclusions, instructions, tags, part assignments and true boolean
flags cannot disappear through a shortcut. Coordinates and exclusion keys have their
own typed scalar parsers/formatters. Versions retain the existing VersionExpression
grammar; no new version syntax is introduced.

`EffectiveArtifactYaml.write/read` uses actual model serialization in both directions.
`EffectiveArtifacts.from` projects an already compiled artifact without traversing
ordinary dependency solutions. The producer preserves optional dependencies, ranges,
effective exclusions, redirects and processing instructions. It does not copy unused
inherited management tables, arbitrary POM build properties, origins, parent/import
graphs or original XML. This is a resolver descriptor, not an effective build POM.

`EffectiveArtifactFingerprint.of` hashes a versioned, length-framed traversal of the
typed semantic content directly into SHA-256. It does not serialize YAML or create a
file. Property order is fixed, semantically set-valued tags/exclusions are normalized,
and dependency/instruction order is retained. Technical entity IDs are excluded.
Transport checksums remain hashes of the actual serialized bytes.

No current MC client behavior is changed merely by adding this artifact. Consuming
these descriptors in the normal resolver is a separate integration step.

Default packaging `jar`, dependency scope `compile`, type `jar` and primitive false flags are omitted. Reading restores these defaults explicitly, independent of model initializers. Serialization uses a detached copy and does not mutate caller values.

Within dependency selectors only, an omitted groupId inherits the root artifact groupId. Reading restores fully qualified operational selectors; writing shortens a detached representation copy. Explicit foreign groups and all exclusion keys remain qualified. Relative and expanded descriptors have the same semantic fingerprint after decoding.

`EffectiveArtifacts.compiled` reconstructs dependency-walk semantics from the parsed
model. It preserves dependency options and global resolution instructions, but does
not recreate original parent/import, license or build-property graphs. Native mc
classpath consumption is optional; original-declaration consumers retain the POM path.
