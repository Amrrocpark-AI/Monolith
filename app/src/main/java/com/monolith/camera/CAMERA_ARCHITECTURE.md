
# MONOLITH Camera System
## Architecture Constitution

### 1. Core Principle

Every independently developable feature must own
its own file, contract, implementation boundary,
state, validation, and tests.

A feature must be removable or replaceable without
breaking unrelated camera features.

### 2. Dependency Rules

- Feature modules must not depend on each other directly.
- Shared contracts must remain minimal and stable.
- Cross-feature coordination belongs to a coordinator.
- No circular dependencies are allowed.
- Android framework APIs belong in implementation layers.
- Core contracts must remain platform-independent.

### 3. Feature Isolation

The following capabilities must have independent
architectural boundaries:

- Camera session lifecycle
- Photo capture
- Video recording
- Zoom
- Focus
- Exposure compensation
- ISO
- Shutter speed
- White balance
- Flash
- Resolution selection
- Photo formats
- Video codecs
- Portrait segmentation
- Person detection
- Object detection
- Target tracking
- Background replacement
- Privacy protection zones
- Color grading
- LUT filters
- Camera profiles
- Local gallery
- Camera interface customization

Each feature must be independently testable.

### 4. Hardware Capability Rules

- Never invent hardware capabilities.
- Unknown support must remain distinguishable
  from explicitly unsupported features.
- Validate requested settings before applying them.
- Never silently ignore unsupported settings.
- Optional features must not disable basic capture.

### 5. Lifecycle and Concurrency

- Session ownership belongs to the session subsystem.
- Capture operations must not overlap unsafely.
- Recording must be finalized before resources
  required by recording are released.
- Resource release must be idempotent.
- State changes must reflect actual operation results.
- Coordination must enforce operation ordering.

### 6. Compatibility and Migration

- Existing public contracts must not be removed
  without a verified migration plan.
- New contracts must not duplicate existing models.
- Search all usages before moving shared types.
- Keep legacy adapters only while they are required.
- Remove obsolete contracts only after tests pass.

### 7. Data and Privacy

- Camera media remains locally managed.
- No mandatory internet dependency.
- No feature may silently upload camera media.
- Privacy protection must be explicit and testable.
- Detection must not be treated as identity recognition.

### 8. Performance

- Avoid unnecessary frame copies.
- Avoid unbounded background tasks.
- Release camera and image-processing resources.
- Keep expensive processing off the UI thread.
- Adapt internal processing to actual device capabilities
  without arbitrarily removing user-facing features.

### 9. Testing Requirements

Every feature must have:

- Unit tests for its rules and validation.
- Failure-path tests.
- Lifecycle and resource-release tests.
- Hardware capability tests where applicable.
- Integration tests at subsystem boundaries.

A successful compilation alone does not prove
that a camera feature works correctly.

### 10. Context Integrity

GitHub source is the source of truth.
Conversation summaries are navigation aids only.

Before every modification:

1. Fetch the current file.
2. Verify its SHA.
3. Inspect dependent contracts and usages.
4. Make one isolated change.
5. Verify the resulting source.
6. Run relevant tests when available.

### Permanent Engineering Rule

Every feature owns its responsibilities, data,
states, dependencies, and tests.

Removing an optional feature must not collapse
the rest of the system.

No shared contract may be broken without
a migration plan and verified tests.

### 11. Mandatory Architecture Context Pointer

This document is the permanent architectural
reference for MONOLITH Camera System.

Every newly created source file must include
a visible architecture reference near its top.

Use the appropriate comment syntax for the file:

Kotlin / Java / C++:
