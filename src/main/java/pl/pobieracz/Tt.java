package pl.pobieracz;
import java.util.*;
import java.util.regex.*;
import org.json.*;
class Tt {
  static List<String> links(String text) {
    List<String> out = new ArrayList<>();
    Matcher m = Pattern.compile("https://(?:[a-z]+\\.)?tiktok\\.com/[\\p{Alnum}._~:/?#\\[\\]@!$&'()*+,;=%-]+",
        Pattern.CASE_INSENSITIVE).matcher(text == null ? "" : text);
    while (m.find()) {
      String url = m.group().replaceAll("[.,;!?]+$", "");
      if (!out.contains(url)) out.add(url);
    }
    return out;
  }
  static List<String> jsonCandidates(String html) {
    List<String> candidates = new ArrayList<>();
    for (String id : new String[]{"__UNIVERSAL_DATA_FOR_REHYDRATION__", "SIGI_STATE"}) {
      Matcher m = Pattern.compile("<script\\b(?=[^>]*\\bid\\s*=\\s*['\"]" + id
          + "['\"])[^>]*>(.*?)</script\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
      if (m.find()) candidates.add(m.group(1).replace("\\u002F", "/").replace("\\/", "/"));
    }
    Matcher scripts = Pattern.compile("<script\\b[^>]*>(.*?)</script\\s*>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
    while (scripts.find()) {
      String body = scripts.group(1);
      if (body.contains("__DEFAULT_SCOPE__") || body.contains("\"ItemModule\"")
          || body.contains("\"itemStruct\"")) candidates.add(body.replace("\\u002F", "/").replace("\\/", "/"));
      Matcher assignment = Pattern.compile("(?:window\\.)?(?:SIGI_STATE|__UNIVERSAL_DATA_FOR_REHYDRATION__)\\s*=\\s*\\{",
          Pattern.DOTALL).matcher(body);
      if (assignment.find()) {
        int start = body.indexOf('{', assignment.start());
        String object = jsonObjectAt(body, start);
        if (object != null) candidates.add(object.replace("\\u002F", "/").replace("\\/", "/"));
      }
    }
    return candidates;
  }
  static String jsonObjectAt(String text, int start) {
    int depth = 0;
    boolean quoted = false;
    boolean escaped = false;
    for (int i = start; i < text.length(); i++) {
      char c = text.charAt(i);
      if (quoted) {
        if (escaped) escaped = false;
        else if (c == '\\') escaped = true;
        else if (c == '"') quoted = false;
      } else if (c == '"') quoted = true;
      else if (c == '{') depth++;
      else if (c == '}' && --depth == 0) return text.substring(start, i + 1);
    }
    return null;
  }
  static JSONObject item(String html) throws Exception {
    return item(html, "unknown", 0, "unknown");
  }
  static JSONObject item(String html, String host, int status, String contentType) throws Exception {
    for (String data : jsonCandidates(html)) {
      try {
        JSONObject root = new JSONObject(data);
        JSONObject struct = findMediaItem(root, new int[]{100000});
        if (struct != null) return struct;
      } catch (JSONException ignored) {
      }
    }
    JSONObject openGraphItem = openGraphItem(html);
    if (openGraphItem != null) return openGraphItem;
    throw new IllegalStateException(diagnostic(html, host, status, contentType));
  }
  static String diagnostic(String html, String host, int status, String contentType) {
    StringBuilder scriptIds = new StringBuilder();
    Matcher scripts = Pattern.compile("<script\\b[^>]*\\bid\\s*=\\s*['\"]([^'\"]+)['\"][^>]*>",
        Pattern.CASE_INSENSITIVE).matcher(html);
    int count = 0;
    while (scripts.find() && count < 6) {
      if (count++ > 0) scriptIds.append(',');
      scriptIds.append(scripts.group(1).replaceAll("[^A-Za-z0-9_-]", ""));
    }
    boolean protectionPage = scriptIds.toString().contains("slardar")
        || containsIgnoreCase(html, "captcha")
        || containsIgnoreCase(html, "verify");
    return "TikTok response has no parsed media; HTTP=" + status
        + " host=" + safeHost(host)
        + " type=" + safeContentType(contentType)
        + " chars=" + html.length()
        + " scriptIds=" + (count == 0 ? "none" : scriptIds)
        + " universal=" + html.contains("__UNIVERSAL_DATA_FOR_REHYDRATION__")
        + " sigi=" + html.contains("SIGI_STATE")
        + " itemStruct=" + html.contains("itemStruct")
        + " ogVideo=" + (meta(html, "og:video") != null || meta(html, "og:video:secure_url") != null)
        + " protection=" + protectionPage;
  }
  static String safeHost(String host) {
    return host != null && host.matches("[A-Za-z0-9.-]{1,253}") ? host : "unknown";
  }
  static String safeContentType(String contentType) {
    if (contentType == null) return "unknown";
    int separator = contentType.indexOf(';');
    String type = separator < 0 ? contentType : contentType.substring(0, separator);
    return type.matches("[A-Za-z0-9.+/-]{1,64}") ? type : "unknown";
  }
  static boolean containsIgnoreCase(String text, String value) {
    return Pattern.compile(Pattern.quote(value), Pattern.CASE_INSENSITIVE).matcher(text).find();
  }
  static JSONObject findMediaItem(Object value, int[] budget) throws Exception {
    if (--budget[0] < 0 || value == null) return null;
    if (value instanceof JSONObject) {
      JSONObject object = (JSONObject) value;
      if ((object.has("id") || object.has("itemId") || object.has("aweme_id"))
          && (object.optJSONObject("video") != null || object.optJSONObject("imagePost") != null)) {
        JSONObject normalized = normalizeItem(object);
        if (hasPlayableMedia(normalized)) return normalized;
      }
      JSONArray keys = object.names();
      if (keys != null) {
        for (int i = 0; i < keys.length(); i++) {
          JSONObject found = findMediaItem(object.opt(keys.getString(i)), budget);
          if (found != null) return found;
        }
      }
    } else if (value instanceof JSONArray) {
      JSONArray array = (JSONArray) value;
      for (int i = 0; i < array.length(); i++) {
        JSONObject found = findMediaItem(array.opt(i), budget);
        if (found != null) return found;
      }
    }
    return null;
  }
  static JSONObject openGraphItem(String html) throws Exception {
    String videoUrl = meta(html, "og:video:secure_url");
    if (videoUrl == null) videoUrl = meta(html, "og:video");
    if (videoUrl == null) videoUrl = meta(html, "og:video:url");
    if (videoUrl == null || !videoUrl.startsWith("https://")) return null;
    JSONObject item = new JSONObject();
    item.put("id", "video");
    String title = meta(html, "og:title");
    item.put("desc", title == null ? "" : title);
    JSONObject author = new JSONObject();
    author.put("uniqueId", "TikTok");
    item.put("author", author);
    JSONObject video = new JSONObject();
    video.put("playAddr", videoUrl);
    video.put("downloadAddr", videoUrl);
    String cover = meta(html, "og:image");
    if (cover != null) video.put("cover", cover);
    item.put("video", video);
    item.put("music", new JSONObject());
    return item;
  }
  static boolean hasPlayableMedia(JSONObject item) {
    if (item == null) return false;
    JSONObject video = item.optJSONObject("video");
    if (video != null && !video.optString("playAddr").isEmpty()) return true;
    if (item.optJSONObject("imagePost") != null) return true;
    JSONObject music = item.optJSONObject("music");
    return music != null && !music.optString("playUrl").isEmpty();
  }
  static String meta(String html, String property) {
    Pattern pattern = Pattern.compile("<meta\\b(?=[^>]*(?:property|name)\\s*=\\s*['\"]"
        + Pattern.quote(property) + "['\"])[^>]*>", Pattern.CASE_INSENSITIVE);
    Matcher tag = pattern.matcher(html);
    if (!tag.find()) return null;
    Matcher content = Pattern.compile("\\bcontent\\s*=\\s*(['\"])(.*?)\\1",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(tag.group());
    if (!content.find()) return null;
    return content.group(2).replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
  }
  static JSONObject normalizeSigi(JSONObject struct) throws Exception {
    return normalizeItem(struct);
  }
  static JSONObject normalizeItem(JSONObject struct) throws Exception {
    JSONObject out = new JSONObject();
    String id = struct.optString("id", "");
    if (id.isEmpty()) id = struct.optString("itemId", "");
    if (id.isEmpty()) id = struct.optString("aweme_id", "");
    if (id.isEmpty()) return out;
    out.put("id", id);
    out.put("desc", struct.optString("desc"));
    JSONObject author = new JSONObject();
    JSONObject authorData = struct.optJSONObject("author");
    String authorName = authorData != null
        ? authorData.optString("uniqueId", authorData.optString("uniqueID",
            authorData.optString("unique_id", authorData.optString("name", authorData.optString("nickname", "")))))
        : struct.optString("authorName", "");
    if (authorName.isEmpty()) authorName = struct.optString("authorName", "");
    author.put("uniqueId", authorName.isEmpty() ? "TikTok" : authorName);
    out.put("author", author);
    JSONObject video = new JSONObject();
    JSONObject videoData = struct.optJSONObject("video");
    if (videoData != null) {
      String cover = urlField(videoData, "cover", "Cover", "originCover", "origin_cover",
          "dynamicCover", "dynamic_cover");
      String playUrl = urlField(videoData, "playAddr", "play_addr", "PlayAddr", "playUrl", "url");
      String downloadUrl = urlField(videoData, "downloadAddr", "download_addr", "DownloadAddr", "downloadUrl");
      if (playUrl.isEmpty()) {
        JSONArray bitrates = videoData.optJSONArray("bitrateInfo");
        if (bitrates == null) bitrates = videoData.optJSONArray("bitrate_info");
        if (bitrates != null && bitrates.length() > 0) {
          JSONObject first = bitrates.optJSONObject(0);
          if (first != null) playUrl = urlField(first, "PlayAddr", "playAddr", "play_addr", "playUrl");
        }
      }
      JSONArray bitrates = videoData.optJSONArray("bitrateInfo");
      if (bitrates == null) bitrates = videoData.optJSONArray("bitrate_info");
      if (bitrates != null && bitrates.length() > 1) {
        JSONObject lowest = bitrates.optJSONObject(bitrates.length() - 1);
        if (lowest != null) {
          String lowUrl = urlField(lowest, "PlayAddr", "playAddr", "play_addr", "playUrl");
          if (!lowUrl.isEmpty()) video.put("low", lowUrl);
        }
      } else if (!playUrl.isEmpty()) {
        video.put("low", playUrl);
      }
      video.put("cover", cover);
      video.put("playAddr", playUrl.isEmpty() ? downloadUrl : playUrl);
      video.put("downloadAddr", downloadUrl.isEmpty() ? playUrl : downloadUrl);
    }
    out.put("video", video);
    JSONObject music = new JSONObject();
    JSONObject musicData = struct.optJSONObject("music");
    if (musicData != null) {
      music.put("playUrl", urlField(musicData, "playUrl", "play_url", "playURL", "PlayUrl",
          "playAddr", "play_addr"));
    }
    out.put("music", music);
    JSONObject imagePost = struct.optJSONObject("imagePost");
    if (imagePost == null) imagePost = struct.optJSONObject("image_post");
    if (imagePost != null) out.put("imagePost", imagePost);
    return out;
  }
  static String urlField(JSONObject object, String... names) {
    for (String name : names) {
      Object value = object.opt(name);
      if (value instanceof String && !((String) value).isEmpty()) return (String) value;
      if (value instanceof JSONObject) {
        String url = urlValue((JSONObject) value);
        if (!url.isEmpty()) return url;
      }
      if (value instanceof JSONArray) {
        JSONArray urls = (JSONArray) value;
        for (int i = 0; i < urls.length(); i++) {
          Object item = urls.opt(i);
          if (item instanceof String && !((String) item).isEmpty()) return (String) item;
          if (item instanceof JSONObject) {
            String url = urlValue((JSONObject) item);
            if (!url.isEmpty()) return url;
          }
        }
      }
    }
    return "";
  }
  static String urlValue(JSONObject data) {
    JSONArray urls = data.optJSONArray("UrlList");
    if (urls == null) urls = data.optJSONArray("urlList");
    if (urls == null) urls = data.optJSONArray("url_list");
    if (urls != null && urls.length() > 0) return urls.optString(0);
    return data.optString("url");
  }
}
