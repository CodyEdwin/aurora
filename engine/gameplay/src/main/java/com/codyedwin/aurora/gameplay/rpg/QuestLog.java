package com.codyedwin.aurora.gameplay.rpg;

import java.util.ArrayList;
import java.util.List;

/**
 * Sequential quest chain for the Vesper Frontier vertical slice. Quests unlock one after another;
 * each objective progresses from generic world events ("relay", "beacon_dawn", "ore", "shrine",
 * "sentinel") so any system can report progress without knowing about quests.
 */
public final class QuestLog {
    public static final class Objective {
        public String key;
        public String description;
        public int target;
        public int progress;
        public boolean done;

        Objective(String key, String description, int target) {
            this.key = key;
            this.description = description;
            this.target = target;
        }
    }

    public static final class Quest {
        public String id;
        public String title;
        public String summary;
        public int rewardXp;
        public List<Objective> objectives = new ArrayList<>();
        public boolean completed;
    }

    /** Emitted when an objective advances or a quest completes. */
    public static final class Update {
        public final String questId;
        public final String questTitle;
        public final String objectiveKey;
        public final int progress;
        public final int target;
        public final boolean questCompleted;
        public final int rewardXp;
        public final boolean allDone;

        Update(Quest q, Objective o, boolean completed, boolean allDone) {
            this.questId = q.id;
            this.questTitle = q.title;
            this.objectiveKey = o.key;
            this.progress = o.progress;
            this.target = o.target;
            this.questCompleted = completed;
            this.rewardXp = q.rewardXp;
            this.allDone = allDone;
        }
    }

    private final List<Quest> quests = new ArrayList<>();
    private int activeIndex;

    public QuestLog() {
        build();
    }

    private void build() {
        quests.clear();
        Quest q1 = new Quest();
        q1.id = "signal_lost";
        q1.title = "Signal Lost";
        q1.summary = "Helios Outpost has gone dark. Restore the comms relay terminal beside the hub.";
        q1.rewardXp = 60;
        q1.objectives.add(new Objective("relay", "Restore the Helios Outpost comms relay", 1));

        Quest q2 = new Quest();
        q2.id = "survey";
        q2.title = "Survey the Frontier";
        q2.summary = "Plant survey pings at the beacons of all four outer regions.";
        q2.rewardXp = 90;
        q2.objectives.add(new Objective("beacon_dawn", "Dawn Expanse survey beacon", 1));
        q2.objectives.add(new Objective("beacon_cobalt", "Cobalt Flats survey beacon", 1));
        q2.objectives.add(new Objective("beacon_wreck", "Meridian Wreck survey beacon", 1));
        q2.objectives.add(new Objective("beacon_monolith", "Monolith Basin survey beacon", 1));

        Quest q3 = new Quest();
        q3.id = "ore_run";
        q3.title = "Ore Run";
        q3.summary = "Mine cobalt crystal deposits with the cutter (aim at a crystal cluster and hold Fire).";
        q3.rewardXp = 70;
        q3.objectives.add(new Objective("ore", "Mine cobalt crystal deposits", 3));

        Quest q4 = new Quest();
        q4.id = "attune";
        q4.title = "Echoes of the Builders";
        q4.summary = "The monoliths resonate with the outpost signal. Attune with the shrine at the basin's heart.";
        q4.rewardXp = 80;
        q4.objectives.add(new Objective("shrine", "Attune with the Monolith shrine", 1));

        Quest q5 = new Quest();
        q5.id = "clear_basin";
        q5.title = "Silence the Wardens";
        q5.summary = "The Sentinel Frames are drawn to the awakened monoliths. Destroy them.";
        q5.rewardXp = 150;
        q5.objectives.add(new Objective("sentinel", "Destroy Sentinel Frames", 6));

        quests.add(q1);
        quests.add(q2);
        quests.add(q3);
        quests.add(q4);
        quests.add(q5);
        activeIndex = 0;
    }

    public List<Quest> quests() {
        return quests;
    }

    public Quest activeQuest() {
        return activeIndex < quests.size() ? quests.get(activeIndex) : null;
    }

    public int activeIndex() {
        return activeIndex;
    }

    public boolean allCompleted() {
        return activeIndex >= quests.size();
    }

    /**
     * Reports a world event. Only the active quest listens; extra progress beyond a finished
     * objective is ignored.
     *
     * @return updates emitted (usually 0 or 1, 2 when a quest completes and unlocks the next)
     */
    public List<Update> notify(String key, int amount) {
        List<Update> updates = new ArrayList<>();
        if (amount <= 0 || allCompleted()) {
            return updates;
        }
        Quest q = activeQuest();
        for (Objective o : q.objectives) {
            if (o.key.equals(key) && !o.done) {
                o.progress = Math.min(o.target, o.progress + amount);
                boolean completed = true;
                for (Objective other : q.objectives) {
                    completed &= other.done || other == o && o.progress >= o.target;
                }
                if (o.progress >= o.target) {
                    o.done = true;
                }
                if (completed) {
                    q.completed = true;
                    activeIndex++;
                    updates.add(new Update(q, o, true, allCompleted()));
                    if (!allCompleted()) {
                        // Inform listeners that the next quest is now live (progress 0/target).
                        Quest next = activeQuest();
                        updates.add(new Update(next, next.objectives.get(0), false, false));
                    }
                } else {
                    updates.add(new Update(q, o, false, false));
                }
                break;
            }
        }
        return updates;
    }

    /** Active quest progress snapshot for the HUD: {done objectives, total objectives}. */
    public int[] activeProgress() {
        Quest q = activeQuest();
        if (q == null) {
            return new int[] {1, 1};
        }
        int done = 0;
        for (Objective o : q.objectives) {
            if (o.done) {
                done++;
            }
        }
        return new int[] {done, q.objectives.size()};
    }

    public void reset() {
        build();
    }

    /** Restores state from a save (progress, done flags, active index). */
    public void restore(int savedActiveIndex, int[][] progress) {
        build();
        int qi = 0;
        for (int q = 0; q < quests.size() && qi < progress.length; q++, qi++) {
            Quest quest = quests.get(q);
            int[] p = progress[qi];
            for (int oi = 0; oi < quest.objectives.size() && oi < p.length; oi++) {
                Objective o = quest.objectives.get(oi);
                o.progress = Math.min(o.target, Math.max(0, p[oi]));
                o.done = o.progress >= o.target;
            }
            boolean all = true;
            for (Objective o : quest.objectives) {
                all &= o.done;
            }
            quest.completed = all;
        }
        activeIndex = Math.max(0, Math.min(savedActiveIndex, quests.size()));
    }
}
