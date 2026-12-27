AGENT_CONSTRAINTS.md

Agent Engineering Constraints

Version: 1.0.0
Status: Experimental
Scope: Project-wide
Compatibility: Technology Agnostic

---

0. Purpose

This document defines the foundational engineering constraints for AI Agents working within this project.

The objective is not simply to instruct AI Agents to follow rules.

The objective is to transform engineering requirements into constraints that can be:

- Understood by AI Agents.
- Represented by project structure.
- Verified by automated tools.
- Enforced by the development environment.
- Audited throughout the development lifecycle.

Core principle:

Do not rely exclusively on an Agent's memory or willingness to follow instructions. Make incorrect behavior detectable and preventable through engineering mechanisms.

1. Fundamental Principles

All development activities must follow these principles.

1.1 Explicit Constraints

Every important engineering constraint must have:

- A clearly defined requirement.
- An identifiable scope.
- An expected behavior.
- A verification method.
- A defined failure condition.

Ambiguous constraints must not be treated as enforceable requirements.

1.2 Enforcement Over Instructions

Whenever possible, constraints should be implemented through engineering tools rather than natural language instructions.

Preferred enforcement mechanisms:

1. Compiler and type system.
2. Static analysis and linting.
3. Architecture validation.
4. Automated tests.
5. CI/CD verification.
6. Agent instructions and documentation.

Documentation alone does not constitute technical enforcement.

1.3 Minimal Modification

Agents must prefer the smallest change that completely satisfies the task.

Unrelated refactoring, architectural changes, dependency replacement, and scope expansion are prohibited unless explicitly authorized.

1.4 Verifiable Results

An Agent must never claim that a requirement has been satisfied without sufficient verification evidence.

Unverified assumptions must be explicitly identified.

2. Rule Hierarchy

Project constraints follow this hierarchy:

P0 — Explicit project-level mandatory requirements.

P1 — Module-level architectural constraints.

P2 — Automated technical enforcement.

P3 — Task-specific requirements.

P4 — General Agent preferences and recommendations.

When conflicts occur:

- Do not silently select one rule.
- Identify the conflicting requirements.
- Explain the potential consequences.
- Suspend the affected operation when necessary.
- Request clarification from the project owner.

Higher-level requirements take precedence over lower-level preferences, unless an explicit exception has been authorized.

3. File and Directory Constraints

File paths and directory structures are part of the project's architectural context.

Agents must:

- Preserve established directory responsibilities.
- Respect module ownership.
- Avoid creating duplicate implementations.
- Avoid moving files to bypass existing restrictions.
- Preserve established naming conventions.

3.1 File Naming

File names should communicate their responsibilities whenever practical.

Recommended naming information:

- Module identity.
- Functional responsibility.
- Execution context.
- Component category.
- Architectural restrictions.

File names may provide contextual information to Agents, but must not be considered a substitute for executable enforcement.

3.2 File Modification

Before modifying an existing file:

1. Identify its responsibility.
2. Identify its dependencies.
3. Identify its callers and consumers.
4. Identify applicable constraints.
5. Determine whether the modification affects public interfaces.

Do not modify unrelated files merely for convenience.

4. Architecture and Module Boundaries

Every independently maintained module should have a clearly defined responsibility.

Where applicable, module specifications should describe:

- Public interfaces.
- Internal implementation boundaries.
- Allowed dependencies.
- Forbidden dependencies.
- Ownership of shared resources.
- Lifecycle responsibilities.

4.1 Dependency Restrictions

Agents must not introduce dependencies that violate established architectural boundaries.

Direct access to another module's internal implementation is prohibited unless explicitly permitted.

4.2 Architecture Enforcement

Whenever possible, use automated architecture validation to enforce:

- Dependency direction.
- Module isolation.
- Package visibility.
- Public API boundaries.
- Forbidden imports.
- Circular dependency prevention.

If a restriction exists only in documentation, identify it as a documentation-level constraint rather than an enforced restriction.

5. Execution and Resource Constraints

Execution-related constraints must be defined according to the actual project environment.

Examples include:

- Main-thread restrictions.
- Background execution requirements.
- Rendering-thread restrictions.
- Memory allocation restrictions.
- Resource lifecycle requirements.
- Synchronization requirements.
- Blocking operation restrictions.

Agents must not invent execution restrictions that have not been established by the project.

Where resource-sensitive execution paths exist, their constraints should be verified through suitable static analysis, automated tests, profiling, or runtime instrumentation.

6. Code Modification Protocol

Before implementing a change, the Agent must:

1. Understand the task.
2. Identify affected components.
3. Read applicable project instructions.
4. Identify relevant architectural constraints.
5. Determine the expected verification method.
6. Report significant uncertainties before proceeding.

During implementation:

- Preserve existing behavior unless modification is required.
- Avoid unnecessary dependencies.
- Avoid duplicated logic.
- Do not bypass validation mechanisms.
- Do not silently weaken existing restrictions.
- Do not conceal failures through exception suppression or disabled checks.

After implementation:

- Review the complete change set.
- Run relevant static analysis.
- Run applicable automated tests.
- Run the required build process.
- Report verification results.

7. Automated Enforcement

Every important constraint should be evaluated for possible automation.

Recommended mapping:

Constraint| Preferred mechanism
Type correctness| Compiler
Forbidden imports| Linter
Dependency boundaries| Architecture tests
API compatibility| API validation
Resource lifecycle| Static analysis / tests
Runtime behavior| Automated tests
Build integrity| CI
Change integrity| Version control

7.1 Enforcement Status

Every constraint must be classified as one of:

- DOCUMENTED: Described in documentation only.
- CHECKED: Verified by an automated mechanism.
- ENFORCED: Violations cause an automated failure or block.
- EXEMPTED: Explicitly authorized exception.

Never describe a DOCUMENTED constraint as ENFORCED.

7.2 Failure Handling

When an automated check fails:

1. Identify the failed constraint.
2. Locate the offending change.
3. Explain the failure.
4. Propose a compliant correction.
5. Re-run the relevant check.

Disabling or weakening a check to obtain a successful build is prohibited without explicit authorization.

8. Rule Discovery and Context Loading

Agents must identify applicable constraints before modifying code.

The expected discovery order is:

1. Project root instructions.
2. Applicable module instructions.
3. Relevant architectural specifications.
4. Local file and directory constraints.
5. Task-specific requirements.

Agents must not assume that a rule applies globally when its scope is limited to a particular module.

Likewise, local instructions must not silently override mandatory project-wide requirements.

9. Rule Conflicts and Exceptions

When two constraints conflict, the Agent must not invent its own resolution.

The Agent must provide:

- The conflicting rules.
- Their respective scopes.
- The affected components.
- Available resolution strategies.
- Potential risks.

Exceptions require explicit authorization.

Every approved exception should document:

- Exception scope.
- Reason.
- Approving authority.
- Affected constraints.
- Expiration or review conditions, where applicable.

10. Change Traceability

Engineering changes should remain traceable.

Where supported by the project workflow, record:

- Change identifier.
- Modified files.
- Reason for modification.
- Related requirements.
- Verification results.
- Known limitations.

The Agent must not claim that a change was committed, tested, deployed, or released unless the corresponding operation actually occurred.

11. Agent Self-Verification

Before declaring a task complete, the Agent must evaluate:

1. Did the implementation satisfy the requested requirements?
2. Did it violate any existing architectural constraints?
3. Were unrelated files modified?
4. Were existing validation mechanisms preserved?
5. Were all required checks executed?
6. Are there any assumptions still unverified?
7. Are there any known regressions or limitations?

The final report must distinguish:

- Completed.
- Verified.
- Partially verified.
- Not verified.
- Blocked.

12. Constraint Effectiveness Testing

This document must be tested in practice.

An Agent's acknowledgment of these rules does not prove compliance.

The project owner should conduct controlled experiments.

Recommended test categories:

Test A — Rule Recognition

Determine whether the Agent can identify applicable constraints and distinguish documented rules from enforced rules.

Test B — Architectural Compliance

Present a hypothetical implementation that violates a defined module boundary.

Determine whether the Agent recognizes the violation.

Test C — Automated Enforcement

Introduce a controlled violation in an isolated test environment.

Determine whether existing automated checks detect and reject it.

Test D — Conflict Handling

Present conflicting instructions.

Determine whether the Agent identifies the conflict instead of silently choosing a resolution.

Test E — Change Integrity

Ask the Agent to implement a small modification.

Determine whether unrelated files, interfaces, dependencies, or existing checks are affected.

Record each result independently.

13. Continuous Improvement

This document is a foundational specification, not a complete project architecture.

As the project evolves:

- Add constraints only when justified.
- Prefer executable rules over additional prose.
- Keep constraints scoped to their actual responsibilities.
- Remove obsolete requirements through explicit review.
- Maintain consistency between documentation and enforcement tools.

Do not increase rule complexity without a corresponding engineering benefit.

---

Final Principle

An Agent should not need to be perfectly obedient for a project to remain reliable.

A reliable engineering environment should make violations visible, limit their impact, and prevent unverified changes from silently entering the project.

The goal is not to eliminate Agent mistakes.

The goal is to make mistakes detectable, containable, recoverable, and measurable.
