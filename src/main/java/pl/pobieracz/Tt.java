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
    Matcher m = Pattern.compile("<script[^>]*id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>", Pattern.DOTALL).matcher(html);
    if (m.find()) return m.group(1);
    m = Pattern.compile("<script[^>]*id=\"SIGI_STATE\"[^>]*>(.*?)</script>", Pattern.DOTALL).matcher(html);
    if (m.find()) return m.group(1);
    return null;
  }
  static JSONObject item(String html) throws Exception {
    String data = json(html);
    if (data == null) throw new IllegalStateException("TikTok page data not found");
    JSONObject root = new JSONObject(data);
    JSONObject universal = root.optJSONObject("__DEFAULT_SCOPE__");
    if (universal != null) {
      JSONObject detail = universal.optJSONObject("webapp.video-detail");
      if (detail != null) {
        JSONObject itemInfo = detail.optJSONObject("itemInfo");
        if (itemInfo != null) {
          JSONObject struct = itemInfo.optJSONObject("itemStruct");
          if (struct != null) return struct;
        }
      }
    }
    JSONObject modules = root.optJSONObject("ItemModule");
    if (modules != null) {
      JSONArray names = modules.names();
      if (names != null) {
        for (int i = 0; i < names.length(); i++) {
          JSONObject struct = modules.optJSONObject(names.getString(i));
          if (struct != null) return normalizeSigi(struct);
        }
      }
    }
    throw new IllegalStateException("Media item not found");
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
    if (urls != null && urls.length() > 0) return urls.optString(0);
    return data.optString("url");
  }
}
