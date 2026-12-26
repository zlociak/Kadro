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
    video.put("best", videoUrl);
    video.put("low", videoUrl);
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
  static class StreamVariant {
    final String url;
    final long bitrate;
    final long size;
    final String label;
    final List<String> alternates;
    StreamVariant(String url, long bitrate, long size, String label, List<String> alternates) {
      this.url = url;
      this.bitrate = bitrate;
      this.size = size;
      this.label = label;
      this.alternates = alternates;
    }
  }
  static String formatResolutionLabel(JSONObject playAddrObj, String gearName) {
    int h = playAddrObj != null ? playAddrObj.optInt("Height", playAddrObj.optInt("height", 0)) : 0;
    int w = playAddrObj != null ? playAddrObj.optInt("Width", playAddrObj.optInt("width", 0)) : 0;
    int minDim = (h > 0 && w > 0) ? Math.min(h, w) : (h > 0 ? h : w);
    if (minDim >= 1000) return "1080p";
    if (minDim >= 700) return "720p";
    if (minDim >= 500) return "540p";
    if (minDim >= 400) return "480p";
    if (minDim >= 300) return "360p";
    if (gearName != null && !gearName.isEmpty()) {
      Matcher m = Pattern.compile("(1080|720|540|480|360)").matcher(gearName);
      if (m.find()) return m.group(1) + "p";
    }
    return "";
  }
  static List<String> urlListOf(JSONObject data) {
    List<String> out = new ArrayList<>();
    if (data == null) return out;
    JSONArray urls = data.optJSONArray("UrlList");
    if (urls == null) urls = data.optJSONArray("urlList");
    if (urls == null) urls = data.optJSONArray("url_list");
    if (urls != null) {
      for (int i = 0; i < urls.length(); i++) {
        String u = urls.optString(i, "");
        if (u.startsWith("https://") && !out.contains(u)) out.add(u);
      }
    }
    String single = data.optString("url", "");
    if (single.startsWith("https://") && !out.contains(single)) out.add(single);
    return out;
  }
  static void addUnique(List<String> target, String url) {
    if (url != null && url.startsWith("https://") && !target.contains(url)) target.add(url);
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
    String nickname = authorData != null ? authorData.optString("nickname", "") : "";
    if (!nickname.isEmpty()) author.put("nickname", nickname);
    out.put("author", author);
    JSONObject statsObj = new JSONObject();
    JSONObject statsData = struct.optJSONObject("stats");
    if (statsData == null) statsData = struct.optJSONObject("statsV2");
    if (statsData != null) {
      long likes = statsData.optLong("diggCount", statsData.optLong("likeCount", 0));
      long shares = statsData.optLong("shareCount", 0);
      long comments = statsData.optLong("commentCount", 0);
      long views = statsData.optLong("playCount", statsData.optLong("viewCount", 0));
      if (likes > 0) statsObj.put("likes", likes);
      if (shares > 0) statsObj.put("shares", shares);
      if (comments > 0) statsObj.put("comments", comments);
      if (views > 0) statsObj.put("views", views);
    }
    out.put("stats", statsObj);
    JSONObject video = new JSONObject();
    JSONObject videoData = struct.optJSONObject("video");
    if (videoData != null) {
      String cover = urlField(videoData, "cover", "Cover", "originCover", "origin_cover",
          "dynamicCover", "dynamic_cover");
      String playUrl = urlField(videoData, "playAddr", "play_addr", "PlayAddr", "playUrl", "url");
      String downloadUrl = urlField(videoData, "downloadAddr", "download_addr", "DownloadAddr", "downloadUrl");

      List<StreamVariant> variants = new ArrayList<>();
      List<String> fallbacks = new ArrayList<>();
      JSONArray bitrates = videoData.optJSONArray("bitrateInfo");
      if (bitrates == null) bitrates = videoData.optJSONArray("bitrate_info");
      if (bitrates != null) {
        for (int i = 0; i < bitrates.length(); i++) {
          JSONObject entry = bitrates.optJSONObject(i);
          if (entry == null) continue;
          JSONObject playObj = entry.optJSONObject("PlayAddr");
          if (playObj == null) playObj = entry.optJSONObject("playAddr");
          if (playObj == null) playObj = entry.optJSONObject("play_addr");
          List<String> urls = urlListOf(playObj);
          String vUrl = urls.isEmpty() ? urlField(entry, "PlayAddr", "playAddr", "play_addr", "playUrl") : urls.get(0);
          if (vUrl.isEmpty()) continue;
          long br = entry.optLong("Bitrate", entry.optLong("bitrate", 0));
          long sz = playObj != null ? playObj.optLong("DataSize", playObj.optLong("data_size", 0)) : 0;
          int vDur = videoData.optInt("duration", videoData.optInt("Duration", 0));
          if (sz <= 0 && br > 0 && vDur > 0) {
            sz = (br * vDur) / 8L;
          }
          String gear = entry.optString("GearName", entry.optString("gear_name", ""));
          String label = formatResolutionLabel(playObj, gear);
          variants.add(new StreamVariant(vUrl, br, sz, label, urls));
          for (String u : urls) addUnique(fallbacks, u);
        }
      }
      variants.sort((a, b) -> Long.compare(b.bitrate, a.bitrate));

      // Never prefer downloadAddr (often watermarked) for "best" quality!
      String bestUrl = !variants.isEmpty() ? variants.get(0).url : playUrl;
      long bestSize = !variants.isEmpty() ? variants.get(0).size : 0;
      String bestLabel = !variants.isEmpty() ? variants.get(0).label : "";

      String mediumUrl = playUrl;
      long mediumSize = 0;
      String mediumLabel = "";
      if (variants.size() >= 3) {
        StreamVariant mid = variants.get(variants.size() / 2);
        mediumUrl = mid.url;
        mediumSize = mid.size;
        mediumLabel = mid.label;
      } else if (mediumUrl.isEmpty() && !variants.isEmpty()) {
        StreamVariant first = variants.get(0);
        mediumUrl = first.url;
        mediumSize = first.size;
        mediumLabel = first.label;
      }

      String lowUrl = !variants.isEmpty() ? variants.get(variants.size() - 1).url : playUrl;
      long lowSize = !variants.isEmpty() ? variants.get(variants.size() - 1).size : 0;
      String lowLabel = !variants.isEmpty() ? variants.get(variants.size() - 1).label : "";

      if (bestUrl.isEmpty()) bestUrl = downloadUrl;
      if (mediumUrl.isEmpty()) mediumUrl = bestUrl;
      if (lowUrl.isEmpty()) lowUrl = mediumUrl;

      addUnique(fallbacks, bestUrl);
      addUnique(fallbacks, mediumUrl);
      addUnique(fallbacks, lowUrl);
      addUnique(fallbacks, playUrl);

      int videoDuration = videoData.optInt("duration", videoData.optInt("Duration", 0));
      if (videoDuration > 0) video.put("duration", videoDuration);
      video.put("cover", cover);
      video.put("best", bestUrl);
      video.put("playAddr", mediumUrl);
      video.put("low", lowUrl);
      video.put("downloadAddr", downloadUrl.isEmpty() ? bestUrl : downloadUrl);
      if (bestSize > 0) video.put("bestSize", bestSize);
      if (mediumSize > 0) video.put("mediumSize", mediumSize);
      if (lowSize > 0) video.put("lowSize", lowSize);
      if (!bestLabel.isEmpty()) video.put("bestLabel", bestLabel);
      if (!mediumLabel.isEmpty()) video.put("mediumLabel", mediumLabel);
      if (!lowLabel.isEmpty()) video.put("lowLabel", lowLabel);
      JSONArray fbArray = new JSONArray();
      for (String u : fallbacks) fbArray.put(u);
      video.put("fallbacks", fbArray);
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
  static String safeFileName(String author, String desc, String id) {
    String cleanAuthor = (author == null ? "tiktok" : author).replaceAll("[^\\p{Alnum}_.-]+", "");
    if (cleanAuthor.isEmpty()) cleanAuthor = "tiktok";
    String cleanDesc = "";
    if (desc != null && !desc.trim().isEmpty()) {
      cleanDesc = desc.replaceAll("#\\S+", "")
          .replaceAll("[^\\p{L}\\p{N} _-]+", " ")
          .trim()
          .replaceAll("\\s+", "_");
      if (cleanDesc.length() > 36) cleanDesc = cleanDesc.substring(0, 36).replaceAll("_+$", "");
    }
    String cleanId = (id == null ? "video" : id).replaceAll("[^\\p{Alnum}_-]+", "");
    if (!cleanDesc.isEmpty()) return cleanAuthor + "_" + cleanDesc;
    return cleanAuthor + "_" + cleanId;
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
