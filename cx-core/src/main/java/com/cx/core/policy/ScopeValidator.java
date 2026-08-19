package com.cx.core.policy;

import com.cx.core.task.TaskScope;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.util.List;

public class ScopeValidator {

    public ScopeValidationResult validate(TaskScope scope, List<String> paths) {
        ScopeValidationResult result = new ScopeValidationResult();
        for (String path : paths) {
            if (isAllowed(scope, path)) {
                result.getAllowedPaths().add(path);
            } else {
                result.getViolations().add(path);
            }
        }
        return result;
    }

    private boolean isAllowed(TaskScope scope, String value) {
        if (value == null || value.trim().length() == 0) {
            return false;
        }
        Path path = Paths.get(value).normalize();
        if (path.isAbsolute() || path.startsWith("..")) {
            return false;
        }
        return matchesNone(scope.getExclude(), path) && matchesInclude(scope.getInclude(), path);
    }

    private boolean matchesInclude(List<String> patterns, Path path) {
        return patterns.isEmpty() || matchesAny(patterns, path);
    }

    private boolean matchesNone(List<String> patterns, Path path) {
        return !matchesAny(patterns, path);
    }

    private boolean matchesAny(List<String> patterns, Path path) {
        for (String pattern : patterns) {
            if (pattern != null && pattern.trim().length() > 0
                    && FileSystems.getDefault().getPathMatcher("glob:" + pattern).matches(path)) {
                return true;
            }
        }
        return false;
    }
}
