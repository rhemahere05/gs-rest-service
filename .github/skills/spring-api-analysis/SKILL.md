---
name: spring-api-analysis
description: Analyze Spring REST controllers and source-defined request and response metadata. Use when reviewing endpoints, API changes, or generated API documentation.
---

# Spring API analysis

## Inputs

Use the requested source scope, Spring and build configuration, relevant
controller and model source, and any documented supported subset.

## Workflow

1. Find REST controllers and resolve supported class- and method-level mappings,
   methods, paths, aliases, and mapping conditions. Report ambiguous or
   unsupported constructs with their source locations.
2. Record request parameter location, name and name origin, type, requiredness,
   and default where determinable. Account for supported implicit parameters,
   optional values, and Spring MVC query-or-form binding.
3. Inspect declared response type, source model fields, explicit status, and
   media conditions. Label unknown values and distinguish declared fields from
   verified serialized properties.
4. Compare the findings with the reference or expected contract when requested;
   cite source locations and separate source evidence from runtime observations.

## Output and safety

Return endpoint identities, inputs, response details, unsupported cases, and
uncertainties. Do not guess runtime registrations, negotiated media,
serialization, or dynamic status. Do not modify source or documentation for a
read-only analysis.
