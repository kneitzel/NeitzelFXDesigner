# Decision provenance

The architecture and bootstrap plan were accepted by Konrad through the Java workspace Wayfinder effort **NeitzelLib FX support in Scene Builder**, culminating in **Choose the initial implementation project and contracts** (Q1–Q15, consolidated 2026-11-12).

The authoritative implementation documents now live here: [initial contract](initial-project-contract.md) and [bootstrap plan](repository-bootstrap-plan.md). Workspace documents retain links here. The original discussion record remains at `docs/issues/2026-11-10/neitzellib-scene-builder/issues/23-choose-initial-project-contract.md` in the Java workspace. On the development workstation that workspace is `/Volumes/PlanckSSD/KI/java`.

## Broader roadmap

The wider authoring/generation and delivery plan remains at `docs/issues/2026-11-10/neitzellib-scene-builder/integration-roadmap.md` in the Java workspace. It covers later binding/generation UI, projection, handoff and packaging gates; this repository's initial contract deliberately covers only its first implementation stage. The selected host architecture shares Kit UI, keeps authoritative documents in their hosts, and isolates application execution in target workers. VoiceOver qualification and remote IDE development remain outside the agreed initial scope.

The throwaway experiments remain in the workspace repository, not in this production foundation. Their captured evidence includes the [shared Kit/standalone result](https://gitea.neitzel.de/konrad/workspace-java/src/commit/65ffa56215ed666dec5db12746346e8a1f2baa08/docs/issues/neitzellib-scene-builder/prototypes/PROTOTYPE-intellij/STANDALONE-RESULTS.md) and [coordinated handoff result](https://gitea.neitzel.de/konrad/workspace-java/src/commit/327311a4f88061324357a13f76295bf191d4cc70/docs/issues/neitzellib-scene-builder/prototypes/PROTOTYPE-intellij/HANDOFF-RESULTS.md). Their bounded test results are not qualification of this new repository.
