package pl.pobieracz;

import android.net.Uri;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class FacebookResolver {
  static final String FB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

  static String cleanFacebookUrl(String candidate) {
    try {
      if (candidate == null || candidate.isEmpty()) return candidate;
      Uri nu = Uri.parse(candidate);
      Uri.Builder b = nu.buildUpon().clearQuery();
      for (String key : nu.getQueryParameterNames()) {
        if ("rdid".equals(key) || "_fb_noscript".equals(key) || "share_url".equals(key)
            || "_rdr".equals(key) || "mibextid".equals(key) || "sfnsn".equals(key)) continue;
        String val = nu.getQueryParameter(key);
        if (val != null) b.appendQueryParameter(key, val);
      }
      return b.build().toString();
    } catch (Exception ignored) {
      return candidate;
    }
  }

  static String unwrapFacebookLoginNext(String candidate) {
    String cur = candidate;
    for (int i = 0; i < 3; i++) {
      try {
        if (cur == null || !cur.contains("/login")) break;
        Uri u = Uri.parse(cur);
        String next = u.getQueryParameter("next");
        if (next == null || next.isEmpty()) break;
        if (!next.startsWith("http://") && !next.startsWith("https://")) {
          next = new URL(new URL(cur), next).toString();
        }
        cur = cleanFacebookUrl(next);
      } catch (Exception ignored) {
        break;
      }
    }
    return cleanFacebookUrl(cur);
  }

  static String extractFacebookCanonicalFromHtml(String html) {
    if (html == null || html.isEmpty()) return null;
    String[] patterns = {
      "<meta[^>]+property=[\"']og:url[\"'][^>]+content=[\"']([^\"']+)[\"']",
      "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:url[\"']",
      "<link[^>]+rel=[\"']canonical[\"'][^>]+href=[\"']([^\"']+)[\"']",
      "<link[^>]+href=[\"']([^\"']+)[\"'][^>]+rel=[\"']canonical[\"']"
    };
    for (String pat : patterns) {
      Matcher m = Pattern.compile(pat, Pattern.CASE_INSENSITIVE).matcher(html);
      if (m.find()) {
        String found = m.group(1).replace("&amp;", "&");
        if (!found.contains("/login") && (found.contains("/reel/") || found.contains("/videos/")
            || found.contains("/watch") || found.contains("story.php"))) {
          return cleanFacebookUrl(found);
        }
      }
    }
    return null;
  }

  static void addStoryPhpCandidates(List<String> out, String u) {
    try {
      if (u == null || !u.contains("story.php")) return;
      Uri uri = Uri.parse(u);
      String fbid = uri.getQueryParameter("story_fbid");
      String id = uri.getQueryParameter("id");
      if (fbid != null && fbid.matches("\\d+")) {
        if (id != null && id.matches("\\d+")) {
          String vUrl = "https://www.facebook.com/" + id + "/videos/" + fbid + "/";
          if (!out.contains(vUrl)) out.add(vUrl);
        }
        String wUrl = "https://www.facebook.com/watch/?v=" + fbid;
        if (!out.contains(wUrl)) out.add(wUrl);
        String rUrl = "https://www.facebook.com/reel/" + fbid + "/";
        if (!out.contains(rUrl)) out.add(rUrl);
      }
    } catch (Exception ignored) {}
  }

  static List<String> candidateUrls(String url) {
    List<String> out = new ArrayList<>();
    String cleaned = unwrapFacebookLoginNext(url);
    String current = cleaned;
    String htmlCanonical = null;
    for (int hop = 0; hop < 6; hop++) {
      HttpURLConnection c = null;
      try {
        c = (HttpURLConnection) new URL(current).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("GET");
        c.setRequestProperty("User-Agent", FB_UA);
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Sec-Fetch-Mode", "navigate");
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        int code = c.getResponseCode();
        String loc = c.getHeaderField("Location");
        if (loc != null && !loc.isEmpty() && code >= 300 && code < 400) {
          if (!loc.startsWith("http")) loc = new URL(new URL(current), loc).toString();
          if (loc.contains("/login")) {
            String unwrapped = unwrapFacebookLoginNext(loc);
            if (!unwrapped.equals(loc) && !unwrapped.contains("/login")) {
              current = unwrapped;
              break;
            }
            break;
          }
          current = cleanFacebookUrl(loc);
          continue;
        }
        if (code >= 200 && code < 300) {
          StringBuilder sb = new StringBuilder();
          try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            char[] chunk = new char[4096];
            int read;
            while (sb.length() < 120000 && (read = br.read(chunk, 0,
                Math.min(chunk.length, 120000 - sb.length()))) != -1) {
              sb.append(chunk, 0, read);
            }
          }
          htmlCanonical = extractFacebookCanonicalFromHtml(sb.toString());
        }
        break;
      } catch (Exception ignored) {
        break;
      } finally {
        if (c != null) c.disconnect();
      }
    }
    String resolved = unwrapFacebookLoginNext(current);
    if (htmlCanonical != null && !out.contains(htmlCanonical)) out.add(htmlCanonical);
    if (resolved != null && !resolved.contains("/login") && !out.contains(resolved)) out.add(resolved);
    addStoryPhpCandidates(out, resolved);
    if (htmlCanonical != null) addStoryPhpCandidates(out, htmlCanonical);
    if (!cleaned.contains("/login") && !out.contains(cleaned)) out.add(cleaned);
    addStoryPhpCandidates(out, cleaned);
    if (out.isEmpty()) out.add(url);
    return out;
  }
}
