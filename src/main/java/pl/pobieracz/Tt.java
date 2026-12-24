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
  static String json(String html) {
    for (String id : new String[]{"__UNIVERSAL_DATA_FOR_REHYDRATION__", "SIGI_STATE"}) {
      Matcher m = Pattern.compile("<script\\b(?=[^>]*\\bid\\s*=\\s*['\"]" + id
          + "['\"])[^>]*>(.*?)</script\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
      if (m.find()) return m.group(1).replace("\\u002F", "/").replace("\\/", "/");
    }
    return null;
  }
  static JSONObject item(String html) throws Exception {
    String data = json(html);
    if (data != null) {
      try {
        JSONObject root = new JSONObject(data);
        JSONObject universal = root.optJSONObject("__DEFAULT_SCOPE__");
        if (universal != null) {
          JSONObject detail = universal.optJSONObject("webapp.video-detail");
          if (detail != null) {
            JSONObject itemInfo = detail.optJSONObject("itemInfo");
            if (itemInfo != null) {
              JSONObject struct = itemInfo.optJSONObject("itemStruct");
              if (hasPlayableMedia(struct)) return struct;
            }
          }
        }
        JSONObject modules = root.optJSONObject("ItemModule");
        if (modules != null) {
          JSONArray names = modules.names();
          if (names != null) {
            for (int i = 0; i < names.length(); i++) {
              JSONObject struct = modules.optJSONObject(names.getString(i));
              if (struct != null) {
                JSONObject normalized = normalizeSigi(struct);
                if (hasPlayableMedia(normalized)) return normalized;
              }
            }
          }
        }
      } catch (JSONException ignored) {
      }
    }
    JSONObject openGraphItem = openGraphItem(html);
    if (openGraphItem != null) return openGraphItem;
    throw new IllegalStateException("Media item not found");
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
    JSONObject out = new JSONObject();
    out.put("id", struct.optString("id"));
    out.put("desc", struct.optString("desc"));
    JSONObject author = new JSONObject();
    author.put("uniqueId", struct.optJSONObject("author") != null
        ? struct.getJSONObject("author").optString("uniqueId")
        : struct.optString("authorName"));
    out.put("author", author);
    JSONObject video = new JSONObject();
    JSONObject videoData = struct.optJSONObject("video");
    if (videoData != null) {
      JSONObject coverData = videoData.optJSONObject("cover");
      video.put("cover", coverData != null ? urlValue(coverData) : videoData.optString("cover"));
      JSONObject playData = videoData.optJSONObject("playAddr");
      video.put("playAddr", playData != null ? urlValue(playData) : videoData.optString("playAddr"));
      JSONObject downloadData = videoData.optJSONObject("downloadAddr");
      video.put("downloadAddr", downloadData != null ? urlValue(downloadData) : videoData.optString("downloadAddr"));
    }
    out.put("video", video);
    JSONObject music = new JSONObject();
    JSONObject musicData = struct.optJSONObject("music");
    if (musicData != null) {
      JSONObject playUrl = musicData.optJSONObject("playUrl");
      music.put("playUrl", playUrl != null ? urlValue(playUrl) : musicData.optString("playUrl"));
    }
    out.put("music", music);
    return out;
  }
  static String urlValue(JSONObject data) {
    JSONArray urls = data.optJSONArray("UrlList");
    if (urls == null) urls = data.optJSONArray("urlList");
    if (urls == null) urls = data.optJSONArray("url_list");
    if (urls != null && urls.length() > 0) return urls.optString(0);
    return data.optString("url");
  }
}
