package com.xz1.notespace;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Immutable local snapshot. Sync metadata is separate from editable note content. */
final class Note {
 static final int MAX_TITLE=120,MAX_BODY=80000,MAX_LABEL=160,MAX_BOOK=80,MAX_NOTES=2000,MAX_REVS=6000;
 final String id,title,body,book,tags,head;
 final long created,modified; final boolean pinned,trash,deleted,dirty;
 Note(String id,String title,String body,String book,String tags,long created,long modified,boolean pinned,boolean trash,boolean deleted,String head,boolean dirty){
  if(!uuid(id)||(!head.isEmpty()&&!uuid(head)))throw new IllegalArgumentException("无效笔记标识");
  if(created<0||modified<created)throw new IllegalArgumentException("无效日期");
  this.id=id;this.title=bounded(title,MAX_TITLE);this.body=bounded(body,MAX_BODY);this.book=bounded(book,MAX_BOOK);this.tags=bounded(tags,MAX_LABEL);this.created=created;this.modified=modified;this.pinned=pinned;this.trash=trash;this.deleted=deleted;this.head=head;this.dirty=dirty;
  if(deleted&&(!title.isEmpty()||!body.isEmpty()||!book.isEmpty()||!tags.isEmpty()||pinned||trash))throw new IllegalArgumentException("无效删除记录");
 }
 static String bounded(String s,int n){if(s==null||s.length()>n||s.indexOf(0)>=0)throw new IllegalArgumentException("笔记内容超出限制");return s;}
 static String uuid(){return UUID.randomUUID().toString();}
 static boolean uuid(String s){return s!=null&&s.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
 static String stable(String s){return UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8)).toString();}
 static String safeTitle(String s){String t=s.trim();return t.isEmpty()?"无标题":t;}
 static String suffix(String value,String tail){return value.substring(0,Math.min(value.length(),MAX_TITLE-tail.length()))+tail;}
 static Note fresh(String title,String body,String book,String tags){long now=System.currentTimeMillis();return new Note(uuid(),title,body,book,tags,now,now,false,false,false,"",true);}
 Note edit(String t,String b,String bk,String tg,boolean p,boolean tr,boolean del){
  if(del){t=b=bk=tg="";p=tr=false;}
  if(title.equals(t)&&body.equals(b)&&book.equals(bk)&&tags.equals(tg)&&pinned==p&&trash==tr&&deleted==del)return this;
  return new Note(id,t,b,bk,tg,created,Math.max(modified,System.currentTimeMillis()),p,tr,del,head,true);
 }
 Note synced(String rid){return new Note(id,title,body,book,tags,created,modified,pinned,trash,deleted,rid,false);}
 Note copyAs(String newId,String newTitle){return new Note(newId,newTitle,body,book,tags,created,modified,pinned,trash,false,"",true);}
 boolean sameContent(Note o){return title.equals(o.title)&&body.equals(o.body)&&book.equals(o.book)&&tags.equals(o.tags)&&pinned==o.pinned&&trash==o.trash&&deleted==o.deleted;}
 boolean sameSnapshot(Note o){return id.equals(o.id)&&sameContent(o)&&created==o.created&&modified==o.modified;}
}
