# Shared Model and binding-target discovery

This is the first stage-4 implementation slice: a read-only binding browser shared by standalone and IntelliJ. The [DirectBinding inspector](direct-binding-inspector.md) now uses discovered targets to start editable declarations. [Converter discovery and DirectBinding validation](converter-validation.md) now extend this slice; [custom ViewModel and Computed metadata](viewmodel-computed-validation.md) extend discovery further. Generated metadata and the complete inspector remain subsequent work.

## Use

Build and Refresh a fixture, expand **Bindings**, open **Discover targets**, and select **Discover bindings**. Select a Model path and direction (`view`, `model`, `both`); compatible targets appear first, followed by unresolved targets and mismatches with explanations. Discovery leaves the authoritative FXML and undo history untouched. Errors leave source editing available.

The document explicitly declares its Model in `<?neitzel-model fixture.model.Person?>`. A missing declaration prompts for it; an example Model is not silently substituted. Fixtures now declare Person for Person/Full Views and Address for their Component resources.

For Person the browser exposes `name`, `rank`, `home`, `home.street`, and `visits`, including Address as the collection element type. The current document's controls are indexed by fx:id. Nested Component internals belong to their own documents. The browser does not offer fx:define objects as scene controls.

## Metadata boundary

The fresh target worker loads classes without initialization and inspects signatures. It never constructs Models, Controllers, providers, controls or Converters, never invokes getters/property accessors, and never starts JavaFX. Application types stay outside both hosts. The independently negotiated `bindings-v5` capability adds the BINDINGS operation; it uses bounded UTF-8 metadata, build/context identity and document revisions, with zero image dimensions. Existing wire operation ordinals remain unchanged.

Model fallback follows NeitzelLib's public read/write JavaBean Attribute rules and simple/complex/collection classification. Nested paths expand to depth four with cycle diagnostics; collection paths expose declared element types without pretending a collection is a single nested Model. Explicit custom BeanInfo is not executed: types requiring it remain unverified, including when ordinary generated bean signatures exist. Custom/replacement ViewModels, built-in message properties and Computed methods now follow the [signature-based selection rules](viewmodel-computed-validation.md). Generated metadata is now supported by the [opt-in processor](generated-model-metadata.md); arbitrary dynamic property APIs remain unresolved.

Targets come from public instance JavaFX observable-property accessors. The runtime requires writable `Property` accessors, so read-only targets remain visible as incompatible. Generic observable signatures and getter types identify the value type; incomplete or contradictory signatures remain unresolved. Component `model` targets use the Component resource's explicit Model declaration instead of treating Object as a specific type. Component resource metadata comes from the selected build; current-document metadata comes from the captured draft.

Compatibility uses boxed declared types and target-runtime assignability: `view` tests Model-to-control, `model` the reverse, and `both` requires both. No implicit numeric/string conversion is assumed. Type mismatches require a compatible Converter; Converter availability and optional capabilities are checked by the DirectBinding inspector. Unknown Object types and collection variance remain unresolved, rather than being advertised as verified bindings. Results are potential type matches, not a check that a target is currently unbound or that all runtime access/injection conditions hold.

## Freshness and limits

Discovery owns a separate workflow so it does not replace the canvas or interactive worker. It uses a leased successful build and a captured current-document overlay. Generation and document-revision checks reject obsolete replies. Document changes clear the target list and require rediscovery; Build and Refresh invalidates the panel. Explicit retained-build selection is identified in the displayed provenance. Closed editors cancel their metadata worker.

FXML parsing disables external entities and DOCTYPE. Inputs, scene-node counts, path expansion, target counts and protocol payloads are bounded. Ambiguous imports, duplicate IDs, missing classes, invalid XML and absent declarations produce diagnostics. Attached-property binding discovery, open child-draft metadata overlays, broader custom metadata and complete collection compatibility remain later extensions, not silently inferred support.

A field matching the FXML ID can supply generic arguments that are erased in the FXML element. For example, declaring `@FXML private ComboBox<String> security` on the controller types both `security.value` and the elements of `security.items`. The worker follows inherited controller fields, control superclasses and JavaFX property interfaces using compiled signatures. An invariant observable-list binding toward the view requires matching element types. Incompatible list elements and unrelated scalar destinations receive a diagnostic. Wildcards and raw selectors retain an unresolved result until the project provides a concrete type.

## Qualification

Tests cover non-initializing signature discovery, nested and collection metadata, direction-dependent assignability, read-only targets, incompatible targets, secure parsing, metadata codec bounds and capability negotiation. Real classpath/module-path Person fixtures check Component Model compatibility and absence of Model, Controller and provider construction/initialization. Connected contracts test the worker protocol in both document adapters; live shared Kit checks use the same browser in standalone and the registered IntelliJ editor and verify source preservation.

Qualification on 2026-11-13 passed: 69 Maven tests and 7 IntelliJ adapter tests; 34 target processes with 424 assertions; connected discovery checks in both document adapters (112 total workflow assertions); live shared-browser checks in standalone and registered IntelliJ for classpath and module-path applications. The existing 48 worker lifecycle cycles, owner-death checks, JavaFX 26 native isolation, package/bytecode boundaries and documentation checks also passed. No new native crash report appeared. Local run logs are `/tmp/binding-bootstrap.log` and `/tmp/binding-registered-ide.log`. The remaining stage-3 human tests are [explicitly skipped by user decision](manual-runtime-navigation.md); automated evidence and reported manual passes remain distinct.

## Build-time metadata for a Native Image

The Designer retains the metadata goal for applications with an existing
GraalVM build. JavaFX Native Image qualification ended on 2026-12-10.

In an existing native build profile, the `native-bindings` goal contributes
FXML binding metadata. Maven runs it in `process-classes`, after resource
processing and compilation, and packages the result in
`META-INF/native-image/<groupId>/<artifactId>-bindings/reachability-metadata.json`.
The goal inspects the actual compiled output and runtime dependencies in a
separate JVM. It shares the Designer's non-initializing XML and compiled
signature discovery. It never creates a View, Model, Component or Converter.

Keep the HEBI FXML annotation processor in the same profile to cover standard
FXML declarations, controller injection and resource globs. With
`reachability-processor:1.0.0-RC5`, declare a resource scope once with
`@ReachableFxResources`, for example
`@ReachableFxResources(value = "/example/views/*.fxml", condition = Object.class)`.
Run it with `-Aproject=<artifactId>` and `-Areachability.outputFormat=1.2.0`.
Toolchain selection belongs to the consuming application's build. The generated
Model and ViewModel metadata from
[the Model processor](generated-viewmodels.md#native-image-metadata) joins
these contributions in the packaged JAR. [HEBI Reachability Annotations](https://github.com/HebiRobotics/reachability-annotations)

Bind the Designer goal once per application module, using the Designer
snapshot installed into the same local Maven repository.

```xml
<plugin>
  <groupId>de.neitzel.fxdesigner</groupId>
  <artifactId>designer-maven-plugin</artifactId>
  <version>${designer.version}</version>
  <executions>
    <execution>
      <id>derive-native-bindings</id>
      <goals><goal>native-bindings</goal></goals>
    </execution>
  </executions>
</plugin>
```

Run a clean build for the complete standalone HEBI and Designer contributions.
If the native profile also supports repeated `package` without `clean`, bind an
additional Maven Clean execution to `initialize`, with
`excludeDefaultDirectories=true` and filesets for
`${project.build.outputDirectory}` and
`${project.build.directory}/generated-sources/annotations`. This restages the
native profile's classes and resources before the annotation processors run.
Otherwise, changing just FXML may leave ordinary Maven compilation and the
HEBI output untouched. The Designer goal independently replaces its own
contribution each time it runs.

Declare the Model on a View with `<?neitzel-model example.Person?>`. Compiled
read-write Bean signatures, their child Models and typed collection getters
work for classes from ordinary dependency JARs. The goal follows referenced
Component/Row `fx:root` documents and `fx:include` resources on the effective
classpath. A dependency should package its own generic HEBI FXML metadata
when its resources use standard FXML operations that are unique to that
dependency.

For declarations whose actual runtime type cannot be inferred, add the
appropriate selection to the goal configuration. Paths are relative to the
compiled classpath root and names are JVM binary names.

```xml
<configuration>
  <resourceTypes>
    <resourceType>example/views/People.fxml#model=example.Person</resourceType>
    <resourceType>example/views/People.fxml#viewModel=example.PersonViewModel</resourceType>
    <resourceType>example/views/People.fxml#row.peopleGrid=external.PersonRow</resourceType>
    <resourceType>example/views/People.fxml#control.editor=javafx.scene.control.TextField</resourceType>
  </resourceTypes>
</configuration>
```

Use `#controller` for a Controller supplied by the application's factory and
`#row.<fx:id>` for a Repeat, Table or DataGrid with an erased or runtime-owned
item type. Use `#control.<fx:id>` when a static FXML factory returns an erased
control type. A concrete return type is resolved from its compiled signature.
DataGrid supports declared Record accessors. Its `groupBy` values identify
columns, whose `attribute` and `groupAttribute` specify the accessed row values.
Legacy Table columns
still follow Table's Bean attribute contract. A declaration whose receiver
cannot be determined fails the build with its resource and binding name.
Mappings are checked for duplicates and unused entries so that moved or
removed declarations require an explicit update.

The goal registers declared observable endpoints and the properties on
statically visible nodes used by Computed invalidation. Application factories
that add unrelated node types at runtime or expose custom dynamic endpoints
need their own metadata. The compiled resource inventory is rebuilt each time.
Removed views and removed declarations stop contributing to the Designer JSON
on the next build. Verify the packaged JAR and run the actual executable with
`--exact-reachability-metadata` at build time and
`-XX:MissingRegistrationReportingMode=Exit` at runtime.
