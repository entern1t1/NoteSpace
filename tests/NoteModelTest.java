package com.xz1.notespace;
import java.net.URI;
import java.util.*;
public final class NoteModelTest {
 static int n;
 static void ck(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
 static void rejected(Runnable r,String msg){try{r.run();throw new AssertionError(msg);}catch(IllegalArgumentException expected){n++;}}
 static String id(String s){return Note.stable(s);}
 static Note note(String name,String title,String body,long stamp){return new Note(id(name),title,body,"reading","tag",1,stamp,false,false,false,"",false);}
 static Revision rev(String s,Note note,String... parents){return new Revision(id(s),Arrays.asList(parents),note);}
 static Note text(Note x,String s,long stamp){return new Note(x.id,x.title,s,x.book,x.tags,x.created,stamp,x.pinned,x.trash,x.deleted,x.head,true);}
 static Note deleted(Note x){return new Note(x.id,"","","","",x.created,x.modified+1,false,false,true,x.head,true);}
 public static void main(String[] args){
  Note x=note("one","title","first",10);Revision first=rev("r1",x);ck(Note.uuid(x.id)&&Note.uuid(first.id),"uuid");ck(Revision.filename(first.filename()),"exact immutable filename");ck(!Revision.filename(first.filename()+"/x"),"not nested");
  ck(!Revision.filename(first.filename().toUpperCase(Locale.ROOT)),"case canonical");ck(!Revision.filename("x.json"),"not app revision");
  ck(first.note.head.equals(first.id)&&!first.note.dirty,"snapshot head");ck(x.edit(x.title,x.body,x.book,x.tags,x.pinned,x.trash,x.deleted)==x,"unchanged edit");
  Note edit=x.edit("new","content","b","tag2",true,false,false);ck(edit.dirty&&edit.title.equals("new")&&edit.pinned,"edit");ck(edit.created==x.created,"created retained");
  Note tomb=edit.edit("ignored","ignored","ignored","ignored",true,true,true);ck(tomb.deleted&&tomb.body.isEmpty()&&tomb.title.isEmpty()&&!tomb.pinned&&!tomb.trash,"clear deleted payload");
  ck(Note.safeTitle(" ").equals("无标题"),"empty title");ck(Note.suffix("a".repeat(120),"（冲突副本）").length()==120,"bounded conflict title");
  rejected(()->new Note("bad","a","","","",0,0,false,false,false,"",true),"invalid id");
  rejected(()->new Note(x.id,"a","","","",2,1,false,false,false,"",true),"invalid date");
  rejected(()->new Note(x.id,"a".repeat(121),"","","",1,1,false,false,false,"",true),"title limit");
  rejected(()->new Note(x.id,"","x".repeat(80001),"","",1,1,false,false,false,"",true),"body limit");
  rejected(()->new Note(x.id,"","data","","",1,1,false,false,true,"",false),"deleted payload not allowed");
  rejected(()->new Revision(id("x"),Arrays.asList(id("x")),x),"self parent");
  rejected(()->new Revision(id("x"),Arrays.asList(first.id,first.id),x),"duplicate parent");
  MergePlan m=MergePlan.make(Arrays.asList(first));ck(m.heads.get(x.id).same(first)&&m.created.isEmpty(),"single root");
  Revision a=rev("a",text(x,"A",20),first.id);Revision b=rev("b",text(x,"B",21),first.id);
  m=MergePlan.make(Arrays.asList(first,a,b));ck(m.conflicts==1&&m.created.size()==2,"divergent heads retained via conflict and merge");Revision head=m.heads.get(x.id);ck(head.note.body.equals("B")&&head.parents.size()==2,"deterministic latest primary+multi-parent");Revision conflict=null;for(Revision r:m.heads.values())if(!r.note.id.equals(x.id))conflict=r;ck(conflict!=null&&conflict.note.body.equals("A")&&conflict.note.title.endsWith("（冲突副本）"),"losing local body preserved");
  MergePlan reordered=MergePlan.make(Arrays.asList(b,first,a));ck(reordered.heads.get(x.id).same(head)&&reordered.heads.get(conflict.note.id).same(conflict),"order independent");
  List<Revision> after=new ArrayList<>(Arrays.asList(first,a,b));after.addAll(m.created);MergePlan again=MergePlan.make(after);ck(again.conflicts==0&&again.created.isEmpty()&&again.heads.size()==2,"idempotent re-sync");
  Revision next=rev("next",text(head.note,"C",30),head.id);after.add(next);ck(MergePlan.make(after).heads.get(x.id).same(next),"linear update after merge");
  Revision del=rev("del",deleted(first.note),first.id);m=MergePlan.make(Arrays.asList(first,a,del));ck(!m.heads.get(x.id).note.deleted&&m.heads.get(x.id).note.body.equals("A"),"concurrent delete does not discard edit");
  m=MergePlan.make(Arrays.asList(first,del));ck(m.heads.get(x.id).note.deleted,"uncontested deletion");
  Revision del2=rev("del2",deleted(first.note),first.id);m=MergePlan.make(Arrays.asList(first,del,del2));ck(m.heads.get(x.id).note.deleted&&m.conflicts==0,"concurrent tombstones converge");
  Revision eq=rev("eq",text(x,"A",25),first.id);m=MergePlan.make(Arrays.asList(first,a,eq));ck(m.conflicts==0&&m.created.size()==1,"same text no duplicate");
  rejected(()->MergePlan.make(Arrays.asList(a)),"missing ancestor refuses");
  rejected(()->MergePlan.make(Arrays.asList(first,new Revision(first.id,Collections.emptyList(),text(x,"altered",30)))),"same revision id mismatch");
  Note y=note("other","other","body",12);rejected(()->MergePlan.make(Arrays.asList(first,rev("y",y,first.id))),"cross-note parent");
  Revision ca=rev("cycle-a",x,id("cycle-b")),cb=rev("cycle-b",x,id("cycle-a"));rejected(()->MergePlan.make(Arrays.asList(ca,cb,first)),"cycle refuses even with other root");
  ArrayList<Revision> branches=new ArrayList<>();branches.add(first);for(int i=0;i<65;i++)branches.add(rev("branch"+i,text(x,"b"+i,30+i),first.id));rejected(()->MergePlan.make(branches),"branch cap");
  URI root=DavAddress.collection("https://example.invalid/dav/NoteSpace");ck(root.toString().endsWith("/NoteSpace/"),"normalizes trailing slash");
  for(String bad:new String[]{"http://example.invalid/notes/","file:///notes/","https://example.invalid/","https://u:p@example.invalid/notes/","https://example.invalid/notes/?a=1","https://example.invalid/notes/#a","https://example.invalid/a/../notes/","https://example.invalid/a/%2e%2e/notes/","https://example.invalid/a/%2f/notes/","https://example.invalid/a/%5c/notes/"," https://example.invalid/notes/","https://example.invalid/a/%0a/"})rejected(()->DavAddress.collection(bad),"insecure root "+bad);
  String f=first.filename();ck(DavAddress.child(root,root.toString()+f).equals(f),"absolute child");ck(DavAddress.child(root,"/dav/NoteSpace/"+f).equals(f),"absolute path child");ck(DavAddress.child(root,f).equals(f),"relative child");
  for(String href:new String[]{"https://other.invalid/dav/NoteSpace/"+f,"http://example.invalid/dav/NoteSpace/"+f,"https://example.invalid:444/dav/NoteSpace/"+f,"/dav/Other/"+f,"/dav/NoteSpace/sub/"+f,"/dav/NoteSpace/"+f+"?secret=1","/dav/NoteSpace/"+f+"#frag","/dav/NoteSpace/file.txt","/dav/NoteSpace/"})ck(DavAddress.child(root,href).isEmpty(),"reject external/unknown "+href);
  ck(DavAddress.user("user@example.invalid")&&!DavAddress.user("name:pass")&&!DavAddress.user("name\n")&&!DavAddress.user(""),"safe Basic user");ck(DavAddress.password("fixture-pass")&&!DavAddress.password("pw\n")&&!DavAddress.password(""),"safe password");
  for(int i=0;i<25;i++){Note nn=note("ordered"+i,"t","x",10);Revision rr=rev("rr"+i,nn);ck(Revision.filename(rr.filename())&&MergePlan.make(Arrays.asList(rr)).heads.size()==1,"generated independent note");}
  System.out.println(n+" note validation, revision DAG, deterministic conflict, tombstone and HTTPS address tests passed");
 }
}
