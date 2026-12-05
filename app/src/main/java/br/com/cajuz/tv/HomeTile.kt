package br.com.cajuz.tv
internal data class HomeTile(val id:String,val title:String,val click:()->Unit,val longClick:(()->Unit)?=null,val channel:MainActivity.Channel?=null,val pkg:String?=null,val nativeItem:HomeApps.Item?=null,val symbol:String?=null)
