package pl.pobieracz;
import java.util.*;
import java.util.regex.*;
class Tt {
  static List<String> links(String text) {
    List<String> out = new ArrayList<>();
    Matcher m = Pattern.compile("https://([a-z]+\\.)?tiktok\\.com/\\S+").matcher(text == null ? "" : text);
    while (m.find()) if (!out.contains(m.group())) out.add(m.group());
    return out;
  }
  static String json(String html) {
    Matcher m = Pattern.compile("<script[^>]*id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>", Pattern.DOTALL).matcher(html);
    return m.find() ? m.group(1) : null;
  }
}
