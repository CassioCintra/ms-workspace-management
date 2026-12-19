package io.github.cassiocintra.workspace_management.adapter.in.web.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateApplicationRequest(@NotBlank @Size(max = 100) String name) {}
