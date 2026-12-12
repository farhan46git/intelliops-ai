package com.intelliops.dto;

public class DashboardStatsResponse {

    private long totalServices;
    private long totalLogs;
    private long infoLogs;
    private long warnLogs;
    private long errorLogs;
    private long criticalLogs;
    private long totalIncidents;
    private long openIncidents;
    private long inProgressIncidents;
    private long resolvedIncidents;

    public DashboardStatsResponse() {
    }

    public long getTotalServices() {
        return totalServices;
    }

    public void setTotalServices(long totalServices) {
        this.totalServices = totalServices;
    }

    public long getTotalLogs() {
        return totalLogs;
    }

    public void setTotalLogs(long totalLogs) {
        this.totalLogs = totalLogs;
    }

    public long getInfoLogs() {
        return infoLogs;
    }

    public void setInfoLogs(long infoLogs) {
        this.infoLogs = infoLogs;
    }

    public long getWarnLogs() {
        return warnLogs;
    }

    public void setWarnLogs(long warnLogs) {
        this.warnLogs = warnLogs;
    }

    public long getErrorLogs() {
        return errorLogs;
    }

    public void setErrorLogs(long errorLogs) {
        this.errorLogs = errorLogs;
    }

    public long getCriticalLogs() {
        return criticalLogs;
    }

    public void setCriticalLogs(long criticalLogs) {
        this.criticalLogs = criticalLogs;
    }

    public long getTotalIncidents() {
        return totalIncidents;
    }

    public void setTotalIncidents(long totalIncidents) {
        this.totalIncidents = totalIncidents;
    }

    public long getOpenIncidents() {
        return openIncidents;
    }

    public void setOpenIncidents(long openIncidents) {
        this.openIncidents = openIncidents;
    }

    public long getInProgressIncidents() {
        return inProgressIncidents;
    }

    public void setInProgressIncidents(long inProgressIncidents) {
        this.inProgressIncidents = inProgressIncidents;
    }

    public long getResolvedIncidents() {
        return resolvedIncidents;
    }

    public void setResolvedIncidents(long resolvedIncidents) {
        this.resolvedIncidents = resolvedIncidents;
    }
}