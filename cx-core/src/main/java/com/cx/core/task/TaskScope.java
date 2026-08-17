package com.cx.core.task;

import java.util.ArrayList;
import java.util.List;

public class TaskScope {
    private List<String> include = new ArrayList<String>();
    private List<String> exclude = new ArrayList<String>();

    public List<String> getInclude() {
        return include;
    }

    public void setInclude(List<String> include) {
        this.include = include == null ? new ArrayList<String>() : include;
    }

    public List<String> getExclude() {
        return exclude;
    }

    public void setExclude(List<String> exclude) {
        this.exclude = exclude == null ? new ArrayList<String>() : exclude;
    }
}
