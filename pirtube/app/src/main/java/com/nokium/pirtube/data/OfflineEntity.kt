package com.nokium.pirtube.data
import androidx.room.Entity
import androidx.room.PrimaryKey
@Entity(tableName="offline_media")
data class OfflineEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val title:String,val sourceUrl:String,val localPath:String,val mediaType:String,val createdAt:Long=System.currentTimeMillis())
