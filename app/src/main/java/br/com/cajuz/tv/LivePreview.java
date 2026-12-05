package br.com.cajuz.tv;
import org.json.*;
/** Legacy disk decoder; no playback engine. */
final class LivePreview {
    static MainActivity.Channel decode(JSONObject src,JSONObject c)throws JSONException{MainActivity.Channel x=new MainActivity.Channel();x.source=src.getString("id");x.name=c.optString("name");x.id=c.optString("id");x.logo=c.optString("logo");x.url=c.optString("url");x.group=c.optString("group");x.country=Visibility.country(c.optString("country"),x.id);x.number=ChannelNumbers.parse(c.optString("number"));return x;}
}
