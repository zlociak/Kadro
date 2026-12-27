package pl.pobieracz;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

class QueueManager {
  enum State { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

  static class Item {
    final int id;
    final String url;
    final String platform;
    volatile String title;
    volatile State state = State.QUEUED;
    volatile int progress = -1;
    volatile String speed = "";
    volatile long eta = -1;
    volatile String error = "";
    volatile String processId = null;
    final CopyOnWriteArrayList<Long> downloadIds = new CopyOnWriteArrayList<>();
    volatile java.lang.Process localProcess = null;
    volatile boolean cancelled = false;

    Item(int id, String url, String title) {
      this.id = id;
      this.url = url;
      this.platform = MediaLinks.platform(url);
      this.title = (title == null || title.trim().isEmpty()) ? url : title.trim();
    }
  }

  interface Listener {
    void onQueueChanged();
  }

  private final AtomicInteger nextId = new AtomicInteger(1);
  private final CopyOnWriteArrayList<Item> items = new CopyOnWriteArrayList<>();
  private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

  interface CancelCallback {
    void cancel(String processId, List<Long> downloadIds);
  }

  private final CancelCallback cancelCallback;

  QueueManager(CancelCallback cancelCallback) {
    this.cancelCallback = cancelCallback;
  }

  void addListener(Listener l) {
    if (l != null && !listeners.contains(l)) listeners.add(l);
  }

  void removeListener(Listener l) {
    listeners.remove(l);
  }

  void notifyChanged() {
    for (Listener l : listeners) l.onQueueChanged();
  }

  synchronized Item add(String url, String title) {
    Item it = new Item(nextId.getAndIncrement(), url, title);
    items.add(it);
    notifyChanged();
    return it;
  }

  /**
   * Claims the next queued item atomically with cancelItem/cancelAll.
   * Returns null when no runnable item remains.
   */
  synchronized Item claimNextQueued() {
    for (Item it : items) {
      if (it.state == State.QUEUED && !it.cancelled) {
        it.state = State.RUNNING;
        it.progress = -1;
        return it;
      }
    }
    return null;
  }

  synchronized boolean hasQueuedItems() {
    for (Item it : items) {
      if (it.state == State.QUEUED && !it.cancelled) return true;
    }
    return false;
  }

  synchronized boolean attachProcessId(Item item, String processId) {
    if (item == null || item.cancelled || item.state != State.RUNNING) return false;
    item.processId = processId;
    return true;
  }

  synchronized boolean attachDownloadId(Item item, long downloadId) {
    if (item == null || item.cancelled || item.state != State.RUNNING || downloadId < 0) return false;
    item.downloadIds.add(downloadId);
    return true;
  }

  synchronized boolean attachLocalProcess(Item item, java.lang.Process process) {
    if (item == null || item.cancelled || item.state != State.RUNNING || process == null) return false;
    item.localProcess = process;
    return true;
  }

  synchronized void detachLocalProcess(Item item, java.lang.Process process) {
    if (item != null && item.localProcess == process) item.localProcess = null;
  }

  private void destroyLocalProcess(Item item) {
    java.lang.Process process = item.localProcess;
    item.localProcess = null;
    if (process != null) {
      try { process.destroyForcibly(); } catch (Throwable ignored) {}
    }
  }

  List<Item> snapshot() {
    return Collections.unmodifiableList(new ArrayList<>(items));
  }

  boolean hasItems() {
    return !items.isEmpty();
  }

  boolean hasActive() {
    for (Item it : items) {
      if (it.state == State.QUEUED || it.state == State.RUNNING) return true;
    }
    return false;
  }

  int countFinished() {
    int n = 0;
    for (Item it : items) {
      if (it.state == State.DONE || it.state == State.FAILED || it.state == State.CANCELLED) n++;
    }
    return n;
  }

  int countFailed() {
    int n = 0;
    for (Item it : items) {
      if (it.state == State.FAILED) n++;
    }
    return n;
  }

  List<String> failedUrls() {
    List<String> out = new ArrayList<>();
    for (Item it : items) {
      if (it.state == State.FAILED) out.add(it.url);
    }
    return out;
  }

  synchronized void cancelItem(int id) {
    for (Item it : items) {
      if (it.id == id && (it.state == State.QUEUED || it.state == State.RUNNING)) {
        it.cancelled = true;
        it.state = State.CANCELLED;
        destroyLocalProcess(it);
        it.speed = "";
        it.eta = -1;
        String pid = it.processId;
        it.processId = null;
        List<Long> downloads = new ArrayList<>(it.downloadIds);
        it.downloadIds.clear();
        if ((pid != null || !downloads.isEmpty()) && cancelCallback != null) {
          cancelCallback.cancel(pid, downloads);
        }
        notifyChanged();
        return;
      }
    }
  }

  synchronized void cancelAll() {
    for (Item it : items) {
      if (it.state == State.QUEUED || it.state == State.RUNNING) {
        it.cancelled = true;
        it.state = State.CANCELLED;
        destroyLocalProcess(it);
        it.speed = "";
        it.eta = -1;
        String pid = it.processId;
        it.processId = null;
        List<Long> downloads = new ArrayList<>(it.downloadIds);
        it.downloadIds.clear();
        if ((pid != null || !downloads.isEmpty()) && cancelCallback != null) {
          cancelCallback.cancel(pid, downloads);
        }
      }
    }
    notifyChanged();
  }

  synchronized void clearFinished() {
    items.removeIf(it -> it.state == State.DONE || it.state == State.FAILED || it.state == State.CANCELLED);
    notifyChanged();
  }

  synchronized void clearFailed() {
    items.removeIf(it -> it.state == State.FAILED);
    notifyChanged();
  }
}
