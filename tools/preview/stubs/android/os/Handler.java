package android.os;
import java.util.*;
/** runs on the test's own clock: Handler.run(ms) */
public class Handler {
    static final class Job { long at; Runnable r; }
    static final List<Job> jobs = new ArrayList<Job>();
    public Handler(Looper l) { }
    public boolean post(Runnable r) { return postDelayed(r, 0); }
    public boolean postDelayed(Runnable r, long d) { Job j = new Job(); j.at = SystemClock.now + d; j.r = r; jobs.add(j); return true; }
    public boolean postAtFrontOfQueue(Runnable r) { r.run(); return true; }
    public void removeCallbacks(Runnable r) { for (Iterator<Job> i = jobs.iterator(); i.hasNext();) if (i.next().r == r) i.remove(); }
    public static void run(long ms) {
        long end = SystemClock.now + ms;
        while (true) {
            Job n = null;
            for (Job j : jobs) if (j.at <= end && (n == null || j.at < n.at)) n = j;
            if (n == null) break;
            jobs.remove(n);
            SystemClock.now = Math.max(SystemClock.now, n.at);
            n.r.run();
        }
        SystemClock.now = end;
    }
}
