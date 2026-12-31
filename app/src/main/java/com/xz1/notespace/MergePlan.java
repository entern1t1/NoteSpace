package com.xz1.notespace;
import java.util.*;
/** Pure deterministic DAG reconciliation; divergent nondeleted heads get durable conflict notes. */
final class MergePlan {
 final Map<String,Revision> heads=new TreeMap<>(); final List<Revision> created=new ArrayList<>(); int conflicts;
 static MergePlan make(Collection<Revision> input){
  if(input.size()>Note.MAX_REVS)throw new IllegalArgumentException("同步版本超过上限");
  TreeMap<String,Revision> all=new TreeMap<>();TreeMap<String,List<Revision>> groups=new TreeMap<>();
  for(Revision r:input){Revision old=all.putIfAbsent(r.id,r);if(old!=null){if(!old.same(r))throw new IllegalArgumentException("同步版本冲突，已停止");continue;}groups.computeIfAbsent(r.note.id,k->new ArrayList<>()).add(r);}
  if(groups.size()>Note.MAX_NOTES)throw new IllegalArgumentException("同步笔记超过上限");
  MergePlan plan=new MergePlan();
  for(Map.Entry<String,List<Revision>> e:groups.entrySet()){
   String nid=e.getKey();List<Revision> rs=e.getValue();Map<String,Integer> indeg=new HashMap<>();Map<String,List<String>> children=new HashMap<>();Set<String> heads=new TreeSet<>();
   for(Revision r:rs){heads.add(r.id);indeg.put(r.id,r.parents.size());}
   for(Revision r:rs)for(String parent:r.parents){Revision p=all.get(parent);if(p==null||!p.note.id.equals(nid))throw new IllegalArgumentException("同步历史不完整，已停止");children.computeIfAbsent(parent,k->new ArrayList<>()).add(r.id);heads.remove(parent);}
   ArrayDeque<String> queue=new ArrayDeque<>();for(String id:indeg.keySet())if(indeg.get(id)==0)queue.add(id);int visited=0;
   while(!queue.isEmpty()){String id=queue.removeFirst();visited++;for(String child:children.getOrDefault(id,Collections.emptyList())){int n=indeg.get(child)-1;indeg.put(child,n);if(n==0)queue.add(child);}}
   if(visited!=rs.size()||heads.isEmpty())throw new IllegalArgumentException("同步历史存在循环，已停止");
   if(heads.size()==1){plan.heads.put(nid,all.get(heads.iterator().next()));continue;}
   if(heads.size()>Revision.MAX_PARENTS)throw new IllegalArgumentException("冲突分支超过上限，已停止");
   ArrayList<Revision> choices=new ArrayList<>();for(String id:heads)choices.add(all.get(id));
   // Prefer preserving live content over a concurrent deletion, then newest timestamp and deterministic ID.
   choices.sort((a,b)->{int c=Boolean.compare(a.note.deleted,b.note.deleted);if(c!=0)return c;c=Long.compare(b.note.modified,a.note.modified);return c!=0?c:b.id.compareTo(a.id);});
   Revision winner=choices.get(0);ArrayList<Note> preserved=new ArrayList<>();preserved.add(winner.note);
   for(int i=1;i<choices.size();i++){Revision other=choices.get(i);if(other.note.deleted)continue;boolean duplicate=false;for(Note n:preserved)if(n.sameContent(other.note)){duplicate=true;break;}if(duplicate)continue;preserved.add(other.note);
    String cid=Note.stable("NoteSpace conflict "+nid+" "+other.id),rid=Note.stable("NoteSpace conflict root "+nid+" "+other.id);
    Note copy=other.note.copyAs(cid,Note.suffix(Note.safeTitle(other.note.title),"（冲突副本）"));Revision cr=new Revision(rid,Collections.emptyList(),copy);
    Revision existing=all.get(rid);if(existing!=null){if(!existing.same(cr))throw new IllegalArgumentException("冲突副本标识不匹配");continue;}
    if(groups.containsKey(cid)||plan.heads.containsKey(cid))throw new IllegalArgumentException("冲突副本标识冲突");
    plan.created.add(cr);plan.heads.put(cid,cr);plan.conflicts++;
   }
   ArrayList<String> parents=new ArrayList<>(heads);String mid=Note.stable("NoteSpace merge "+nid+" "+String.join(",",parents));
   Revision merged=new Revision(mid,parents,winner.note);if(all.containsKey(mid))throw new IllegalArgumentException("合并版本标识冲突");
   plan.created.add(merged);plan.heads.put(nid,merged);
  }
  if(all.size()+plan.created.size()>Note.MAX_REVS||plan.heads.size()>Note.MAX_NOTES)throw new IllegalArgumentException("同步合并超过上限");
  return plan;
 }
}
