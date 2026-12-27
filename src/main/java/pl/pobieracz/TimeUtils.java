package pl.pobieracz;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

class TimeUtils {

  /**
   * Parses SS, MM:SS, or HH:MM:SS into non-negative seconds.
   * Returns -1 if empty or invalid (e.g. "::: ", "1:99", "abc").
   */
  static int parseSeconds(String raw) {
    if (raw == null) return -1;
    String s = raw.trim();
    if (s.isEmpty()) return -1;
    String[] parts = s.split(":", -1);
    if (parts.length > 3) return -1;
    int[] nums = new int[parts.length];
    for (int i = 0; i < parts.length; i++) {
      String part = parts[i].trim();
      if (part.isEmpty() || !part.matches("\\d{1,4}")) return -1;
      try {
        nums[i] = Integer.parseInt(part);
      } catch (NumberFormatException e) {
        return -1;
      }
    }
    if (parts.length == 1) {
      return nums[0];
    } else if (parts.length == 2) {
      if (nums[1] >= 60) return -1;
      return nums[0] * 60 + nums[1];
    } else {
      if (nums[1] >= 60 || nums[2] >= 60) return -1;
      return nums[0] * 3600 + nums[1] * 60 + nums[2];
    }
  }

  static String formatSeconds(int seconds) {
    if (seconds < 0) return "0:00";
    int h = seconds / 3600;
    int m = (seconds % 3600) / 60;
    int s = seconds % 60;
    if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
    return String.format(Locale.ROOT, "%d:%02d", m, s);
  }

  static String formatTrimToken(int seconds) {
    return formatSeconds(Math.max(0, seconds));
  }

  static String formatCount(long n) {
    if (n >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000.0);
    if (n >= 1_000L) return String.format(Locale.ROOT, "%.1fK", n / 1_000.0);
    return String.valueOf(n);
  }

  /**
   * Validates optional trim inputs.
   * Returns null if valid, or a short reason key:
   *   "invalid_start", "invalid_end", "order", "exceeds"
   */
  static String validateTrim(String startRaw, String endRaw, int maxDurationSec) {
    String ts = startRaw == null ? "" : startRaw.trim();
    String te = endRaw == null ? "" : endRaw.trim();
    if (ts.isEmpty() && te.isEmpty()) return null;
    int start = ts.isEmpty() ? 0 : parseSeconds(ts);
    if (start < 0) return "invalid_start";
    int end = te.isEmpty() ? -1 : parseSeconds(te);
    if (!te.isEmpty() && end < 0) return "invalid_end";
    if (end >= 0 && end <= start) return "order";
    if (maxDurationSec > 0 && (start >= maxDurationSec || (end >= 0 && end > maxDurationSec))) {
      return "exceeds";
    }
    return null;
  }

  static String makeFileName(String template, String author, String desc, String id) {
    String safeAuthor = (author == null ? "media" : author).replaceAll("[^\\p{Alnum}_.-]+", "");
    if (safeAuthor.isEmpty()) safeAuthor = "media";
    String safeId = (id == null ? "item" : id).replaceAll("[^\\p{Alnum}_-]+", "");
    if (safeId.isEmpty()) safeId = "item";
    String safeDesc = "";
    if (desc != null && !desc.trim().isEmpty()) {
      safeDesc = desc.replaceAll("#\\S+", "")
          .replaceAll("[^\\p{L}\\p{N} _-]+", " ")
          .trim()
          .replaceAll("\\s+", "_");
      if (safeDesc.length() > 40) safeDesc = safeDesc.substring(0, 40).replaceAll("_+$", "");
    }
    if ("short".equals(template)) {
      return Tt.safeFileName(safeAuthor, "", safeId);
    }
    if ("title_only".equals(template)) {
      return safeDesc.isEmpty() ? (safeAuthor + "_" + safeId) : safeDesc;
    }
    if ("date_author".equals(template)) {
      String date = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
      return date + "_" + safeAuthor + "_" + (safeDesc.isEmpty() ? safeId : safeDesc);
    }
    return Tt.safeFileName(safeAuthor, desc, safeId);
  }

  /**
   * Returns true only when an error looks like a stale yt-dlp extractor / signature error
   * worth retrying after an engine update (never on cancel, disk full, bad trim, or private videos).
   */
  static boolean isRetryableYtdlError(String message) {
    if (message == null || message.isEmpty()) return false;
    String m = message.toLowerCase(Locale.ROOT);
    if (m.contains("no space") || m.contains("enospc")
        || m.contains("private") || m.contains("login")
        || m.contains("sign in") || m.contains("age")
        || m.contains("copyright") || m.contains("removed")
        || m.contains("not available in your country")
        || m.contains("unable to resolve host") || m.contains("network is unreachable")
        || m.contains("interrupted") || m.contains("cancelled") || m.contains("canceled")
        || m.contains("ffmpeg") && m.contains("invalid")) {
      return false;
    }
    return m.contains("signature") || m.contains("nsig")
        || m.contains("unable to extract") || m.contains("http error 403")
        || m.contains("unsupported url") || m.contains("extractor")
        || m.contains("player response") || m.contains("sabr")
        || m.contains("bot");
  }
}
