package com.xz1.notespace;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import okhttp3.*;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Manual, bounded HTTPS WebDAV sync. Never follows redirects or overwrites existing revision files. */
final class DavClient {
 final Secrets.Config cfg;final AtomicBoolean cancel;final OkHttpClient http;static final int MAX_LIST_BYTES=2*1024*1024;
 static OkHttpClient client(){return new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).connectTimeout(15,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS).writeTimeout(20,TimeUnit.SECONDS).callTimeout(45,TimeUnit.SECONDS).build();}
 DavClient(Secrets.Config c,AtomicBoolean x){cfg=c;cancel=x;http=client();}
 static final class Response{final int code;final byte[] data;Response(int c,byte[] d){code=c;data=d;}}
 void active()throws IOException{if(cancel.get()||Thread.currentThread().isInterrupted())throw new IOException("已取消，已保存的本地内容不会丢失");}
 static Request makeRequest(Secrets.Config cfg,String method,URI uri,byte[] body,String type,String condition)throws IOException{
  if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||!cfg.root.getHost().equalsIgnoreCase(uri.getHost())||DavAddress.port(cfg.root)!=DavAddress.port(uri)||uri.getRawUserInfo()!=null||uri.getRawQuery()!=null||uri.getRawFragment()!=null)throw new IOException("拒绝不安全的连接");
  boolean collection=uri.equals(cfg.root);String child=collection?"":DavAddress.child(cfg.root,uri.toString());if(!collection&&child.isEmpty())throw new IOException("拒绝云端目录外的路径");
  if(!(method.equals("PROPFIND")&&collection||method.equals("MKCOL")&&collection||method.equals("GET")&&!collection||method.equals("PUT")&&!collection&&"*".equals(condition)))throw new IOException("拒绝不安全的 WebDAV 操作");
  Request.Builder b=new Request.Builder().url(uri.toString()).header("Authorization",Credentials.basic(cfg.user,cfg.password,StandardCharsets.UTF_8)).header("Accept-Encoding","identity");
  if(method.equals("PROPFIND"))b.header("Depth","1");if(condition!=null)b.header("If-None-Match",condition);
  RequestBody payload=body==null?null:RequestBody.create(body,MediaType.get(type));return b.method(method,payload).build();
 }
 Response request(String method,URI uri,byte[] body,String type,String condition,int max)throws IOException{
  active();Request req=makeRequest(cfg,method,uri,body,type,condition);
  try(okhttp3.Response r=http.newCall(req).execute()){
   int code=r.code();if(code>=300&&code<400)throw new IOException("拒绝 WebDAV 重定向，请填写真实 HTTPS 文件夹地址");
   if(code<200||code>=300||max==0)return new Response(code,new byte[0]);
   ResponseBody response=r.body();if(response==null)throw new IOException("云端响应为空");
   long length=response.contentLength();if(length>max)throw new IOException("云端响应超过安全上限");
   try(InputStream in=response.byteStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){active();if(out.size()+n>max)throw new IOException("云端响应超过安全上限");out.write(b,0,n);}return new Response(code,out.toByteArray());}
  }
 }
 static IOException status(int code){if(code==401||code==403)return new IOException("WebDAV 账号、密码或访问权限无效");if(code==404)return new IOException("专用 WebDAV 文件夹不存在，请先创建");return new IOException("WebDAV 请求失败（HTTP "+code+"）");}
 List<String> list()throws Exception{
  byte[] b="<?xml version=\"1.0\" encoding=\"utf-8\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>".getBytes(StandardCharsets.UTF_8);
  Response r=request("PROPFIND",cfg.root,b,"application/xml; charset=utf-8",null,MAX_LIST_BYTES);if(r.code!=207)throw status(r.code);return parseDirectory(cfg.root,r.data,cancel);
 }
 static List<String> parseDirectory(URI root,byte[] data,AtomicBoolean stop)throws Exception{
  if(data.length>MAX_LIST_BYTES)throw new IOException("云端响应超过安全上限");String xml=new String(data,StandardCharsets.UTF_8);String up=xml.toUpperCase(Locale.ROOT);if(up.contains("<!DOCTYPE")||up.contains("<!ENTITY"))throw new IOException("拒绝含外部实体的目录响应");
  XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);p.setInput(new StringReader(xml));TreeSet<String> names=new TreeSet<>();
  boolean multistatus=false;int event;while((event=p.next())!=XmlPullParser.END_DOCUMENT){if(stop.get())throw new IOException("已取消");if(event!=XmlPullParser.START_TAG)continue;if("DAV:".equals(p.getNamespace())&&"multistatus".equals(p.getName()))multistatus=true;
   if("DAV:".equals(p.getNamespace())&&"href".equals(p.getName())){String name=DavAddress.child(root,p.nextText().trim());if(!name.isEmpty()){names.add(name);if(names.size()>Note.MAX_REVS)throw new IOException("云端同步版本超过上限");}}
  }
  if(!multistatus)throw new IOException("WebDAV 目录响应无效");return new ArrayList<>(names);
 }
 void createCollection()throws Exception{Response r=request("MKCOL",cfg.root,null,null,null,0);if(r.code!=201&&r.code!=405)throw status(r.code);list();}
 Revision fetch(String name)throws Exception{
  if(!Revision.filename(name))throw new IOException("同步文件名无效");URI target=URI.create(cfg.root.toString()+name);
  Response r=request("GET",target,null,null,null,NoteCodec.MAX_FILE_BYTES);if(r.code!=200)throw status(r.code);
  Revision rev=NoteCodec.parseRevision(new String(r.data,StandardCharsets.UTF_8));if(!rev.filename().equals(name))throw new IOException("云端文件与同步版本不匹配");return rev;
 }
 void upload(Revision r)throws Exception{
  active();URI target=URI.create(cfg.root.toString()+r.filename());byte[] body=NoteCodec.revision(r).getBytes(StandardCharsets.UTF_8);
  if(body.length>NoteCodec.MAX_FILE_BYTES)throw new IOException("同步文件超限");
  Response put=request("PUT",target,body,"application/json; charset=utf-8","*",0);
  if(put.code!=200&&put.code!=201&&put.code!=204&&put.code!=412&&put.code!=409)throw status(put.code);
  // Even on a conditional collision, never attempt overwrite; compare retrieved immutable data.
  Revision visible=fetch(r.filename());if(!visible.same(r))throw new IOException("云端同名版本内容不同，已停止，不覆盖文件");
 }
 static final class SyncResult {final int downloaded,uploaded,conflicts;SyncResult(int d,int u,int c){downloaded=d;uploaded=u;conflicts=c;}}
 SyncResult sync(NoteStore store)throws Exception{
  List<String> names=list();List<Revision> remote=new ArrayList<>();Set<String> present=new HashSet<>();long bytes=0;
  for(String name:names){active();Revision r=fetch(name);bytes+=NoteCodec.revision(r).getBytes(StandardCharsets.UTF_8).length;if(bytes>NoteCodec.MAX_SYNC_BYTES)throw new IOException("云端同步历史超过安全上限");if(!present.add(r.id))throw new IOException("云端同步标识重复");remote.add(r);}
  active();store.snapshotDirty();NoteStore.Result merged=store.merge(remote);active();
  // Publish ancestors before descendants, so interrupted uploads cannot create a new incomplete history.
  List<Revision> pending=new ArrayList<>();for(Revision r:merged.revisions)if(!present.contains(r.id))pending.add(r);int uploaded=0;
  while(!pending.isEmpty()){boolean progress=false;for(Iterator<Revision> it=pending.iterator();it.hasNext();){active();Revision r=it.next();if(!present.containsAll(r.parents))continue;upload(r);present.add(r.id);it.remove();uploaded++;progress=true;}if(!progress)throw new IOException("同步父版本缺失，未覆盖任何云端文件");}
  return new SyncResult(remote.size(),uploaded,merged.conflicts);
 }
}
