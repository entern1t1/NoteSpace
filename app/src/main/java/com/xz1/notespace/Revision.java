package com.xz1.notespace;
import java.util.*;
/** Immutable append-only revision. No remote update or delete is necessary. */
final class Revision {
 static final int MAX_PARENTS=64;
 final String id; final List<String> parents; final Note note;
 Revision(String id,List<String> parents,Note note){
  if(!Note.uuid(id)||parents==null||parents.size()>MAX_PARENTS)throw new IllegalArgumentException("无效同步版本");
  TreeSet<String> set=new TreeSet<>(parents);if(set.size()!=parents.size())throw new IllegalArgumentException("重复父版本");
  for(String p:set)if(!Note.uuid(p)||p.equals(id))throw new IllegalArgumentException("无效父版本");
  this.id=id;this.parents=Collections.unmodifiableList(new ArrayList<>(set));this.note=note.synced(id);
 }
 static Revision snapshot(Note n){return new Revision(Note.uuid(),n.head.isEmpty()?Collections.emptyList():Collections.singletonList(n.head),n);}
 boolean same(Revision r){return id.equals(r.id)&&parents.equals(r.parents)&&note.sameSnapshot(r.note);}
 String filename(){return "nt-"+note.id+"-"+id+".json";}
 static boolean filename(String s){return s!=null&&s.length()==81&&s.startsWith("nt-")&&s.endsWith(".json")&&s.charAt(39)=='-'&&Note.uuid(s.substring(3,39))&&Note.uuid(s.substring(40,76));}
}
