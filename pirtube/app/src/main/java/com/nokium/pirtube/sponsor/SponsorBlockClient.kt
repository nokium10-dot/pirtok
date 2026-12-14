package com.nokium.pirtube.sponsor
import com.nokium.pirtube.net.PirTubeNetwork
import org.json.JSONArray
import java.net.URLEncoder
data class SponsorSegment(val start:Double,val end:Double,val category:String)
object SponsorBlockClient {
 fun segments(videoId:String):List<SponsorSegment> {
  val id=URLEncoder.encode(videoId,"UTF-8")
  val json=JSONArray(PirTubeNetwork.get("https://sponsor.ajay.app/api/skipSegments?videoID=$id&categories=%5B%22sponsor%22,%22selfpromo%22,%22interaction%22%5D"))
  return (0 until json.length()).mapNotNull { i -> val item=json.optJSONObject(i)?:return@mapNotNull null;val range=item.optJSONArray("segment")?:return@mapNotNull null;if(range.length()<2)return@mapNotNull null;SponsorSegment(range.optDouble(0),range.optDouble(1),item.optString("category")) }
 }
}
