package io.github.thiagojosetj.gym.data.local.row;

/**
 * Single invalidation emission combining change signals from every table read by Home's dashboard
 * so UI updates happen from one atomic transaction rather than racing independent LiveDatas.
 */
public class DashboardTriggerRow {
    public long routineStamp;
    public long routineCount;
    public long slotCount;
    public long adjustmentCount;
    public long sessionStamp;
    public long goalStamp;
    public long templateStamp;
}
