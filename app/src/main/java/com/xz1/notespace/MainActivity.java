package com.xz1.notespace;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {
 final Handler main=new Handler(Looper.getMainLooper());final ExecutorService worker=Executors.newSingleThreadExecutor();
 NoteStore store;Secrets secrets;SharedPreferences prefs;boolean dark,closed,busy,resumed;AtomicBoolean stop;
 int paper,card,ink,muted,accent,nav;LinearLayout root;EditText searchBox,title,body,book,tags;TextView saveState,pinButton,countLabel,notebookButton,emptyHeading,emptyDetail,emptyButton,editorHead;LinearLayout editorMeta;View editorTitleGap,editorMetaGap,editorSaveGap;boolean editorCompact;
 ListView list;NotesAdapter adapter;String screen="home",query="",notebook="";int filter=0;
 Note active;boolean persisted;Runnable pendingSave,pendingSearch;String pendingExportId="";
 static final int BACKUP_EXPORT=101,BACKUP_IMPORT=102,NOTE_EXPORT=103,TEXT_IMPORT=104;
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("ui",0);store=new NoteStore(this);secrets=new Secrets(this);colors();if(b!=null){query=b.getString("query","");notebook=b.getString("notebook","");filter=b.getInt("filter",0);pendingExportId=b.getString("exportId","");String id=b.getString("edit","");Note n=id.isEmpty()?null:store.get(id);if(n!=null&&!n.deleted&&!n.trash){showEditor(n,true);return;}if(b.getBoolean("settings")){showSettings();return;}}showHome();}
 @Override protected void onResume(){super.onResume();resumed=true;if(screen.equals("home"))scheduleUpdate();}
 @Override protected void onPause(){resumed=false;flush();super.onPause();}
 boolean mayAutoUpdate(){return resumed&&!closed&&!busy&&screen.equals("home")&&(searchBox==null||!searchBox.hasFocus());}
 void scheduleUpdate(){ReleaseUpdater.schedule(this,"NoteSpace",this::mayAutoUpdate);}
 @Override protected void onSaveInstanceState(Bundle b){flush();b.putString("query",query);b.putString("notebook",notebook);b.putInt("filter",filter);b.putString("exportId",pendingExportId);b.putBoolean("settings",screen.equals("settings"));if(active!=null&&screen.equals("editor"))b.putString("edit",active.id);super.onSaveInstanceState(b);}
 @Override protected void onDestroy(){closed=true;if(pendingSave!=null)main.removeCallbacks(pendingSave);if(pendingSearch!=null)main.removeCallbacks(pendingSearch);if(stop!=null)stop.set(true);worker.shutdownNow();super.onDestroy();}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void colors(){int mode=prefs.getInt("theme",0);dark=mode==2||mode==0&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
  paper=dark?0xff1b1e24:0xffFFFFFF;card=dark?0xff292e37:0xffedf2f7;ink=dark?0xffeef1f5:0xff182631;muted=dark?0xffb3bdca:0xff627180;accent=dark?0xff8cc5f4:0xff2585d7;nav=dark?0xff242a33:0xfff2f5f9;
  getWindow().setStatusBarColor(paper);getWindow().setNavigationBarColor(paper);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
 }
 LinearLayout v(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
 GradientDrawable shape(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
 TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
 TextView button(String s,Runnable action){TextView b=label(s,14,accent,true);b.setGravity(Gravity.CENTER);b.setBackground(shape(card,19));b.setPadding(dp(9),dp(6),dp(9),dp(6));b.setMinHeight(dp(45));b.setOnClickListener(w->action.run());return b;}
 void gap(LinearLayout l,int h){l.addView(new View(this),-1,dp(h));}
 LinearLayout page(){colors();root=v();root.setPadding(dp(12),dp(9),dp(12),dp(10));root.setBackgroundColor(paper);root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();return root;}
 AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,dark?AlertDialog.THEME_DEVICE_DEFAULT_DARK:AlertDialog.THEME_DEVICE_DEFAULT_LIGHT);}
 void info(String t,String m){if(!closed&&!isFinishing())dialog().setTitle(t).setMessage(m).setPositiveButton("确定",null).show();}
 void brief(String s){if(!closed)Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void hideKeyboard(){try{View f=getCurrentFocus();if(f!=null)((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(),0);}catch(Exception ignored){}}
 void header(String heading,Runnable back){LinearLayout bar=row();if(back!=null)bar.addView(button("‹",back),dp(42),dp(45));TextView h=label(heading,27,ink,true);h.setPadding(dp(back==null?0:9),0,0,0);bar.addView(h,new LinearLayout.LayoutParams(0,dp(48),1));h.setGravity(Gravity.CENTER_VERTICAL);root.addView(bar,-1,dp(49));}
 EditText field(String hint,String value,int max,boolean single,int size){
  EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setTextColor(ink);e.setHintTextColor(muted);e.setTextSize(size);e.setSingleLine(single);e.setBackground(shape(card,15));e.setPadding(dp(12),dp(8),dp(12),dp(8));e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI|(single?EditorInfo.IME_ACTION_DONE:0));return e;
 }
 String date(long millis){return new SimpleDateFormat("M月d日 HH:mm",Locale.CHINA).format(new Date(millis));}
 String today(){return new SimpleDateFormat("yyyy年M月d日 EEEE",Locale.CHINA).format(new Date());}
 void showHome(){if(!flush())return;hideKeyboard();screen="home";active=null;persisted=false;title=body=book=tags=null;page();if(resumed)scheduleUpdate();
  LinearLayout top=row();TextView h=label("笺间",30,ink,true);top.addView(h,new LinearLayout.LayoutParams(0,dp(50),1));h.setGravity(Gravity.CENTER_VERTICAL);
  top.addView(button("设置",this::showSettings),dp(66),dp(45));root.addView(top);
  countLabel=label("把日常写下一点。",13,muted,false);root.addView(countLabel,-1,dp(24));gap(root,8);
  searchBox=field("搜索标题、正文、笔记本、标签",query,160,true,14);root.addView(searchBox,-1,dp(45));gap(root,8);
  LinearLayout filters=row();String[] opts={"全部","置顶","回收站"};for(int i=0;i<opts.length;i++){final int f=i;TextView b=button(opts[i],()->{filter=f;query=searchBox.getText().toString();showHome();});if(i==filter){b.setTextColor(dark?0xff142b46:Color.WHITE);b.setBackground(shape(accent,18));}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(40),1);lp.setMargins(dp(2),0,dp(2),0);filters.addView(b,lp);}root.addView(filters);gap(root,5);
  notebookButton=button(notebook.isEmpty()?"全部笔记本  ▾":notebook+"  ▾",this::chooseNotebook);notebookButton.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);notebookButton.setVisibility(filter==2?View.GONE:View.VISIBLE);root.addView(notebookButton,-1,dp(40));
  list=new ListView(this);list.setDivider(null);list.setDividerHeight(0);list.setPadding(0,dp(3),0,dp(4));list.setClipToPadding(false);adapter=new NotesAdapter();list.setAdapter(adapter);FrameLayout feed=new FrameLayout(this);feed.addView(list,new FrameLayout.LayoutParams(-1,-1));LinearLayout empty=v();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(24),dp(12),dp(24),dp(12));ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.note_mark);empty.addView(mark,dp(65),dp(65));gap(empty,12);emptyHeading=label(filter==2?"回收站为空":query.isEmpty()?"留下一点日常":"没有找到笔记",19,ink,true);emptyHeading.setGravity(Gravity.CENTER);empty.addView(emptyHeading,-1,-2);gap(empty,9);emptyDetail=label(filter==2?"被移入回收站的笔记会在这里保留。":query.isEmpty()?"写下灵感、读书笔记，或今天的故事。":"试试标题、正文、标签里的其他词。",14,muted,false);emptyDetail.setGravity(Gravity.CENTER);empty.addView(emptyDetail,-1,-2);emptyButton=button("写一条笔记",()->newNote(false));if(filter!=2){gap(empty,15);empty.addView(emptyButton,dp(138),dp(45));}else emptyButton=null;feed.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);root.addView(feed,new LinearLayout.LayoutParams(-1,0,1));
  list.setOnItemClickListener((a,w,pos,id)->{Note n=store.get(adapter.rows.get(pos).id);if(n==null||n.deleted)return;if(n.trash)noteMenu(n);else showEditor(n,true);});
  list.setOnItemLongClickListener((a,w,pos,id)->{Note n=store.get(adapter.rows.get(pos).id);if(n!=null&&!n.deleted)noteMenu(n);return true;});
  if(filter!=2){LinearLayout footer=row();TextView diary=button("日记",()->newNote(true));TextView add=button("＋ 新建",()->newNote(false));add.setTextColor(dark?0xff142b46:Color.WHITE);add.setBackground(shape(accent,22));footer.addView(diary,new LinearLayout.LayoutParams(0,dp(49),1));LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,dp(49),2);ap.leftMargin=dp(8);footer.addView(add,ap);root.addView(footer);}
  else {TextView hint=label("点击笔记恢复或永久删除",12,muted,false);hint.setGravity(Gravity.CENTER);root.addView(hint,-1,dp(36));}
  searchBox.addTextChangedListener(watch(()->{query=searchBox.getText().toString();if(pendingSearch!=null)main.removeCallbacks(pendingSearch);pendingSearch=()->{if(screen.equals("home"))refreshList();};main.postDelayed(pendingSearch,180);}));
  refreshList();
 }
 TextWatcher watch(Runnable r){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int c,int a){}public void onTextChanged(CharSequence s,int start,int before,int count){r.run();}public void afterTextChanged(Editable e){}};}
 void chooseNotebook(){List<String> books=store.notebooks();ArrayList<String> names=new ArrayList<>();names.add("全部笔记本");names.addAll(books);dialog().setTitle("筛选笔记本").setItems(names.toArray(new String[0]),(d,i)->{notebook=i==0?"":books.get(i-1);showHome();}).setNegativeButton("取消",null).show();}
 void refreshList(){if(!screen.equals("home")||adapter==null)return;try{adapter.rows=store.list(query,notebook,filter);adapter.notifyDataSetChanged();countLabel.setText(adapter.rows.size()+" 条"+(filter==2?"回收站笔记":filter==1?"置顶笔记":"笔记")+(adapter.rows.isEmpty()?" · "+(filter==2?"回收站为空":"还没有符合条件的笔记"):""));boolean generic=query.isEmpty()&&notebook.isEmpty()&&filter==0;emptyHeading.setText(filter==2?"回收站为空":generic?"留下一点日常":"没有找到笔记");emptyDetail.setText(filter==2?"被移入回收站的笔记会在这里保留。":generic?"写下灵感、读书笔记，或今天的故事。":"试试标题、正文、标签里的其他词。");if(emptyButton!=null)emptyButton.setVisibility(generic?View.VISIBLE:View.GONE);}catch(Exception ex){brief("无法读取笔记");}}
 final class NotesAdapter extends BaseAdapter {
  List<Note> rows=Collections.emptyList();public int getCount(){return rows.size();}public Object getItem(int n){return rows.get(n);}public long getItemId(int n){return n;}
  final class Holder {TextView t,p,m;Holder(TextView t,TextView p,TextView m){this.t=t;this.p=p;this.m=m;}}
  public View getView(int pos,View reuse,android.view.ViewGroup parent){
   Holder h;if(reuse==null){LinearLayout outer=v();outer.setPadding(dp(1),dp(4),dp(1),dp(4));LinearLayout box=v();box.setPadding(dp(14),dp(12),dp(14),dp(11));box.setBackground(shape(card,21));
    TextView t=label("",17,ink,true);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);box.addView(t);gap(box,7);TextView p=label("",14,muted,false);p.setMaxLines(2);p.setEllipsize(TextUtils.TruncateAt.END);box.addView(p);gap(box,8);TextView m=label("",11,muted,false);m.setSingleLine(true);m.setEllipsize(TextUtils.TruncateAt.END);box.addView(m);outer.addView(box,-1,-2);h=new Holder(t,p,m);outer.setTag(h);reuse=outer;
   }else h=(Holder)reuse.getTag();Note n=rows.get(pos);h.t.setText((n.pinned?"★  ":"")+Note.safeTitle(n.title));String preview=n.body.trim();h.p.setText(preview.isEmpty()?"（空白笔记）":preview);h.m.setText(date(n.modified)+(n.book.isEmpty()?"":" · "+n.book)+(n.tags.isEmpty()?"":" · "+n.tags));return reuse;
  }
 }
 void newNote(boolean diary){Note n=Note.fresh(diary?today():"","",diary?"日记":notebook,"");showEditor(n,false);}
 void showEditor(Note n,boolean saved){screen="editor";active=n;persisted=saved;editorCompact=false;page();LinearLayout bar=row();bar.addView(button("‹ 返回",this::leaveEditor),dp(70),dp(45));editorHead=label("笔记",22,ink,true);editorHead.setGravity(Gravity.CENTER_VERTICAL);editorHead.setSingleLine(true);editorHead.setEllipsize(TextUtils.TruncateAt.END);editorHead.setPadding(dp(8),0,0,0);editorHead.setOnClickListener(w->{if(editorCompact){hideKeyboard();body.clearFocus();root.requestFocus();updateEditorCompact();}});bar.addView(editorHead,new LinearLayout.LayoutParams(0,dp(45),1));pinButton=button(n.pinned?"取消置顶":"置顶",this::toggleEditorPin);bar.addView(pinButton,dp(86),dp(44));bar.addView(button("⋯",this::editorMenu),dp(42),dp(44));root.addView(bar,-1,dp(49));gap(root,5);
  title=field("标题",n.title,Note.MAX_TITLE,true,21);title.setTypeface(null,Typeface.BOLD);root.addView(title,-1,dp(51));gap(root,6);editorTitleGap=root.getChildAt(root.getChildCount()-1);
  editorMeta=row();book=field("笔记本",n.book,Note.MAX_BOOK,true,13);tags=field("标签（可直接写）",n.tags,Note.MAX_LABEL,true,13);editorMeta.addView(book,new LinearLayout.LayoutParams(0,dp(43),1));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(0,dp(43),1);mp.leftMargin=dp(7);editorMeta.addView(tags,mp);root.addView(editorMeta);gap(root,7);editorMetaGap=root.getChildAt(root.getChildCount()-1);
  body=field("开始写吧 · 支持 Markdown 纯文本",n.body,Note.MAX_BODY,false,17);body.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);body.setGravity(Gravity.TOP|Gravity.START);body.setHorizontallyScrolling(false);body.setVerticalScrollBarEnabled(true);body.setPadding(dp(13),dp(13),dp(13),dp(13));body.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));gap(root,6);editorSaveGap=root.getChildAt(root.getChildCount()-1);
  saveState=label(saved?"已保存 · "+date(n.modified):"新笔记 · 输入后自动保存",12,muted,false);saveState.setGravity(Gravity.CENTER_VERTICAL);root.addView(saveState,-1,dp(24));
  TextWatcher w=watch(this::scheduleSave);title.addTextChangedListener(w);book.addTextChangedListener(w);tags.addTextChangedListener(w);body.addTextChangedListener(w);
  final LinearLayout editorRoot=root;root.getViewTreeObserver().addOnGlobalLayoutListener(()->{if(screen.equals("editor")&&root==editorRoot)updateEditorCompact();});body.setOnFocusChangeListener((view,focus)->updateEditorCompact());root.requestFocus();
 }
 // On short XZ1-style screens, keep a useful body-writing viewport while the keyboard is open.
 // Title/notebook/tag/auto-save views live in the same editor and are only hidden, never recreated.
 void updateEditorCompact(){if(!screen.equals("editor")||body==null||title==null||root.getHeight()<=0)return;boolean compact=body.hasFocus()&&root.getHeight()<dp(340);if(compact==editorCompact)return;editorCompact=compact;int vis=compact?View.GONE:View.VISIBLE;title.setVisibility(vis);editorMeta.setVisibility(vis);editorTitleGap.setVisibility(vis);editorMetaGap.setVisibility(vis);saveState.setVisibility(vis);editorSaveGap.setVisibility(vis);editorHead.setText(compact?"正文 · "+Note.safeTitle(title.getText().toString()):"笔记");editorHead.setTextSize(compact?14:22);editorHead.setContentDescription(compact?"显示标题与标签":"笔记");}
 void scheduleSave(){if(!screen.equals("editor"))return;if(pendingSave!=null)main.removeCallbacks(pendingSave);saveState.setText("正在保存…");pendingSave=()->flush();main.postDelayed(pendingSave,550);}
 boolean flush(){if(!screen.equals("editor")||active==null||title==null)return true;if(pendingSave!=null)main.removeCallbacks(pendingSave);
  try{Note n=active.edit(title.getText().toString(),body.getText().toString(),book.getText().toString(),tags.getText().toString(),active.pinned,false,false);
   if(!persisted&&n.title.isEmpty()&&n.body.isEmpty()&&n.book.isEmpty()&&n.tags.isEmpty()&&!n.pinned){active=n;saveState.setText("新笔记 · 输入后自动保存");return true;}
   if(n!=active||!persisted){store.save(n);active=n;persisted=true;}saveState.setText("已保存 · "+active.body.codePointCount(0,active.body.length())+" 字符 · "+date(active.modified));return true;
  }catch(Exception e){if(saveState!=null)saveState.setText("保存失败，请留在此页重试");brief("笔记尚未保存，请重试");return false;}
 }
 void leaveEditor(){if(flush()){hideKeyboard();screen="home";active=null;title=body=book=tags=null;showHome();}}
 void toggleEditorPin(){if(!flush())return;try{Note n=active.edit(active.title,active.body,active.book,active.tags,!active.pinned,false,false);store.save(n);active=n;persisted=true;pinButton.setText(n.pinned?"取消置顶":"置顶");saveState.setText("已保存 · "+date(n.modified));}catch(Exception e){brief("无法保存置顶状态");}}
 void editorMenu(){if(!flush())return;dialog().setTitle("笔记操作").setItems(new String[]{"Markdown 预览","插入 Markdown 格式","复制正文","导出 Markdown","移入回收站"},(d,i)->{if(i==0)previewMarkdown();else if(i==1)markdownTools();else if(i==2){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("笺间正文",body.getText().toString()));brief("已复制正文");}else if(i==3){if(!persisted){brief("先输入笔记内容");return;}exportNote(active);}else if(persisted)trash(active,true);else leaveEditor();}).setNegativeButton("取消",null).show();}
 void markdownTools(){String[] names={"标题 #","无序列表 -","待办 - [ ]","引用 >","加粗 **"};String[] syntax={"# ","- ","- [ ] ","> ","****"};dialog().setTitle("插入 Markdown").setItems(names,(d,i)->{int a=Math.max(0,body.getSelectionStart()),b=Math.max(a,body.getSelectionEnd());if(i==4){String selected=body.getText().subSequence(a,b).toString();body.getText().replace(a,b,"**"+selected+"**");body.setSelection(Math.min(body.length(),a+2+selected.length()));}else{body.getText().replace(a,b,syntax[i]);body.setSelection(Math.min(body.length(),a+syntax[i].length()));}body.requestFocus();}).setNegativeButton("取消",null).show();}
 void previewMarkdown(){SpannableStringBuilder out=new SpannableStringBuilder();String[] lines=body.getText().toString().split("\\n",-1);for(String original:lines){String line=original;int size=0;boolean quote=false;if(line.startsWith("### ")){size=18;line=line.substring(4);}else if(line.startsWith("## ")){size=20;line=line.substring(3);}else if(line.startsWith("# ")){size=23;line=line.substring(2);}else if(line.startsWith("- [ ] ")){line="□ "+line.substring(6);}else if(line.startsWith("- [x] ")||line.startsWith("- [X] ")){line="☑ "+line.substring(6);}else if(line.startsWith("- ")){line="• "+line.substring(2);}else if(line.startsWith("> ")){line="│ "+line.substring(2);quote=true;}
  int start=out.length();int at=0;while(at<line.length()){int a=line.indexOf("**",at);if(a<0){out.append(line.substring(at));break;}int b=line.indexOf("**",a+2);if(b<0){out.append(line.substring(at));break;}out.append(line.substring(at,a));int bs=out.length();out.append(line.substring(a+2,b));if(out.length()>bs)out.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),bs,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);at=b+2;}int end=out.length();if(end>start&&size>0){out.setSpan(new android.text.style.AbsoluteSizeSpan(size,true),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);out.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}if(end>start&&quote)out.setSpan(new android.text.style.ForegroundColorSpan(muted),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);out.append("\n");}
  TextView text=label("",16,ink,false);text.setText(out);text.setTextIsSelectable(true);text.setLineSpacing(dp(5),1f);text.setPadding(dp(18),dp(10),dp(18),dp(18));ScrollView sc=new ScrollView(this);sc.addView(text);dialog().setTitle("Markdown 预览").setView(sc).setPositiveButton("关闭",null).show();}
 void noteMenu(Note n){if(n.trash){dialog().setTitle(Note.safeTitle(n.title)).setItems(new String[]{"恢复笔记","导出 Markdown","永久删除"},(d,i)->{if(i==0)trash(n,false);else if(i==1)exportNote(n);else permanent(n);}).setNegativeButton("取消",null).show();}
 else dialog().setTitle(Note.safeTitle(n.title)).setItems(new String[]{n.pinned?"取消置顶":"置顶","编辑","导出 Markdown","移入回收站"},(d,i)->{if(i==0){try{store.save(n.edit(n.title,n.body,n.book,n.tags,!n.pinned,false,false));refreshList();}catch(Exception e){brief("保存失败");}}else if(i==1)showEditor(n,true);else if(i==2)exportNote(n);else trash(n,true);}).setNegativeButton("取消",null).show();}
 void trash(Note n,boolean toTrash){Runnable move=()->{try{Note x=n.edit(n.title,n.body,n.book,n.tags,n.pinned,toTrash,false);store.save(x);if(screen.equals("editor")){screen="home";active=null;title=body=book=tags=null;showHome();}else refreshList();brief(toTrash?"已移入回收站":"已恢复");}catch(Exception e){brief("保存失败，笔记未移除");}};
  if(toTrash)dialog().setTitle("移入回收站？").setMessage("可在回收站恢复。同步时回收状态也会同步。").setNegativeButton("取消",null).setPositiveButton("移入",(d,w)->move.run()).show();else move.run();}
 void permanent(Note n){dialog().setTitle("永久删除这条笔记？").setMessage("这会从笔记列表及回收站删除当前正文，之后无法在应用内恢复。已同步的历史版本文件可能仍保留旧正文；这不是安全擦除。下一次手动同步会发布删除状态。").setNegativeButton("取消",null).setPositiveButton("永久删除",(d,w)->{try{store.save(n.edit("","","","",false,false,true));refreshList();brief("已删除");}catch(Exception e){brief("删除失败");}}).show();}
 void showSettings(){if(!flush())return;hideKeyboard();screen="settings";active=null;title=body=book=tags=null;page();header("设置",this::showHome);
  ScrollView scroll=new ScrollView(this);LinearLayout content=v();scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  section(content,"版本更新");setting(content,"检查更新","GitHub · "+version(),()->ReleaseUpdater.check(this,"NoteSpace",true,()->resumed&&!closed&&!busy&&screen.equals("settings")));
  section(content,"外观");setting(content,"主题",new String[]{"跟随系统","浅色","深色"}[Math.max(0,Math.min(2,prefs.getInt("theme",0)))],this::chooseTheme);
  section(content,"云端同步 · 可选");setting(content,"WebDAV 连接",secrets.saved()?"已配置 · 仅本机加密保存":"未配置 · 本地可正常使用",this::connectionDialog);
  setting(content,"测试连接","只读取专用文件夹，不写入",()->network(0));setting(content,"创建专用云文件夹","仅创建已填写的目录",this::createCloud);setting(content,"手动同步","合并云端和本地笔记，保留冲突副本",this::confirmSync);
  setting(content,"清除本机连接","不会删除云端或本机笔记",()->dialog().setTitle("清除已保存的连接？").setMessage("不会删除任何笔记。").setPositiveButton("清除",(d,w)->{if(secrets.clear())showSettings();else brief("清除失败");}).setNegativeButton("取消",null).show());
  section(content,"导入与备份");setting(content,"导出全部笔记 JSON","包括回收站；不包含账号或密码",()->confirmBackup(true));setting(content,"导入备份 JSON","同名标识冲突时另存副本",()->confirmBackup(false));setting(content,"导入 Markdown / TXT","新建一条笔记，保留原文",()->openDocument(TEXT_IMPORT,"*/*"));
  section(content,"关于");setting(content,"关于笺间","版本 "+version(),this::about);gap(content,12);
  TextView privacy=label("笔记默认只保存在本机。没有广告、分析服务、后台定时同步。手动同步时，独立 WebDAV 文件夹会保留版本历史。备份文件和云端 JSON 未额外加密，请妥善保管。",13,muted,false);privacy.setLineSpacing(dp(3),1f);content.addView(privacy);gap(content,15);
 }
 void section(LinearLayout host,String text){gap(host,12);TextView t=label(text,15,accent,true);host.addView(t,-1,dp(26));}
 void setting(LinearLayout host,String title,String detail,Runnable action){LinearLayout box=v();box.setPadding(dp(13),dp(10),dp(13),dp(10));box.setBackground(shape(card,17));box.setOnClickListener(w->action.run());box.addView(label(title,16,ink,true));gap(box,5);TextView d=label(detail,12,muted,false);d.setMaxLines(3);box.addView(d);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(7);host.addView(box,p);}
 void chooseTheme(){dialog().setTitle("主题").setSingleChoiceItems(new String[]{"跟随系统","浅色","深色"},prefs.getInt("theme",0),(d,i)->{prefs.edit().putInt("theme",i).apply();d.dismiss();showSettings();}).setNegativeButton("取消",null).show();}
 void connectionDialog(){LinearLayout l=v();l.setPadding(dp(18),dp(6),dp(18),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(l);
  TextView desc=label("填写独立笔记文件夹的完整 HTTPS 地址。例如 https://app.koofr.net/dav/Koofr/NoteSpace/。建议使用应用专用密码。保存连接不会联网。",13,muted,false);l.addView(desc);gap(l,10);
  EditText url=field("HTTPS 文件夹地址",secrets.url(),2048,true,14);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);l.addView(url,-1,dp(48));gap(l,8);
  EditText user=field("账号",secrets.user(),256,true,14);user.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);l.addView(user,-1,dp(48));gap(l,8);
  EditText pw=field(secrets.saved()?"已保存；同地址同账号可留空":"密码","",512,true,14);pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);pw.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);pw.setSaveEnabled(false);pw.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);l.addView(pw,-1,dp(48));
  AlertDialog d=dialog().setTitle("WebDAV 连接").setView(scroll).setNegativeButton("取消",null).setPositiveButton("保存",null).create();d.show();if(d.getWindow()!=null)d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{secrets.save(url.getText().toString().trim(),user.getText().toString().trim(),pw.getText().toString());pw.setText("");d.dismiss();showSettings();brief("连接已加密保存，尚未联网");}catch(IllegalArgumentException e){url.setError(e.getMessage());}catch(Exception e){info("无法保存","请检查连接信息或重新输入密码。原有设置保留。");}});
 }
 void createCloud(){dialog().setTitle("创建专用 WebDAV 文件夹？").setMessage("只尝试创建已配置的文件夹，不删除、不覆盖已有文件夹。请确认地址确实是你的笔记专用目录。").setNegativeButton("取消",null).setPositiveButton("创建",(d,w)->network(1)).show();}
 void confirmSync(){if(!secrets.saved()){info("未配置 WebDAV","请先在设置中配置并测试连接。离线写笔记不受影响。");return;}
  dialog().setTitle("手动同步笔记？").setMessage("会下载专用文件夹中的笺间版本，并将本地修改作为新的 JSON 版本上传。同步不会删除或覆盖已有云端文件；并发修改保留冲突副本。云端保留历史正文，JSON 未额外加密。").setNegativeButton("取消",null).setPositiveButton("同步",(d,w)->network(2)).show();}
 void network(int kind){if(!secrets.saved()){info("WebDAV","请先配置连接。");return;}runTask(kind==0?"正在测试连接":kind==1?"正在创建专用目录":"正在同步笔记",cancel->{
   Secrets.Config cfg;try{cfg=secrets.read();}catch(Exception e){throw new IOException("无法解密连接，请重新输入密码");}if(cfg==null)throw new IOException("尚未配置连接");
   DavClient client=new DavClient(cfg,cancel);if(kind==0){int n=client.list().size();return "连接成功，专用目录中有 "+n+" 个笺间版本文件；没有写入。";}
   if(kind==1){client.createCollection();return "目录可用，可进行手动同步。";}
   DavClient.SyncResult r=client.sync(store);return "同步完成：读取 "+r.downloaded+" 个版本，上传 "+r.uploaded+" 个新版本，生成 "+r.conflicts+" 条冲突副本。未覆盖原有文件。";
  });}
 interface Task{String run(AtomicBoolean cancel)throws Exception;}
 void runTask(String heading,Task task){if(busy){brief("有任务正在进行");return;}busy=true;AtomicBoolean cancel=new AtomicBoolean(false);stop=cancel;ProgressDialog pd=new ProgressDialog(this,dark?AlertDialog.THEME_DEVICE_DEFAULT_DARK:AlertDialog.THEME_DEVICE_DEFAULT_LIGHT);pd.setMessage(heading+"…");pd.setCancelable(false);pd.setButton(DialogInterface.BUTTON_NEGATIVE,"取消",(d,w)->{cancel.set(true);});pd.show();pd.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(w->{cancel.set(true);pd.setMessage("正在取消…");});
  worker.execute(()->{String result;boolean ok;try{result=task.run(cancel);ok=true;}catch(Exception e){String message=e.getMessage();if(e instanceof IOException&&message!=null&&(message.startsWith("WebDAV")||message.startsWith("云端")||message.startsWith("拒绝")||message.startsWith("已取消")||message.startsWith("无法")||message.startsWith("同步")||message.startsWith("文件")||message.startsWith("备份")))result=message;else if(e instanceof IllegalArgumentException||e instanceof IllegalStateException||e instanceof org.json.JSONException)result="内容或格式无效，或已达到安全上限。";else result="未能完成操作，请检查网络、文件或权限。";result+="\n本机笔记保留；若同步中途停止，已上传的新版本不会被覆盖，可重试。";ok=false;}
   String text=result;boolean success=ok;main.post(()->{if(closed)return;pd.dismiss();busy=false;stop=null;if(screen.equals("home"))refreshList();info(success?"完成":"未完成",text);});
  });}
 void confirmBackup(boolean export){if(export)dialog().setTitle("导出笔记备份？").setMessage("JSON 包含笔记正文及回收站内容，不包含 WebDAV 账号、密码或连接配置。文件未加密，请选择安全位置。").setNegativeButton("取消",null).setPositiveButton("选择保存位置",(d,w)->createDocument(BACKUP_EXPORT,"application/json","笺间备份-"+new SimpleDateFormat("yyyyMMdd-HHmm",Locale.US).format(new Date())+".json")).show();
  else dialog().setTitle("导入笺间备份？").setMessage("保留现有笔记；同标识同内容跳过，内容不同时另存为导入副本。").setNegativeButton("取消",null).setPositiveButton("选择文件",(d,w)->openDocument(BACKUP_IMPORT,"*/*")).show();}
 void exportNote(Note n){pendingExportId=n.id;String title=Note.safeTitle(n.title);StringBuilder safe=new StringBuilder();for(int i=0;i<title.length()&&safe.length()<60;i++){char c=title.charAt(i);safe.append(Character.isISOControl(c)||c==92||"/:*?\"<>|".indexOf(c)>=0?'_':c);}createDocument(NOTE_EXPORT,"text/markdown",safe+".md");}
 void createDocument(int request,String type,String name){try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE,name),request);}catch(Exception e){brief("没有可用的文件选择器");}}
 void openDocument(int request,String type){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type),request);}catch(Exception e){brief("没有可用的文件选择器");}}
 byte[] read(Uri u,int max,AtomicBoolean cancel)throws IOException{try(InputStream in=getContentResolver().openInputStream(u);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("文件无法读取");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(cancel.get())throw new IOException("已取消");if(out.size()+n>max)throw new IOException("文件超过大小限制");out.write(b,0,n);}return out.toByteArray();}}
 String decode(byte[] b)throws IOException{try{String s=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();return s.startsWith("\ufeff")?s.substring(1):s;}catch(CharacterCodingException e){throw new IOException("文件不是有效 UTF-8 文本");}}
 void write(Uri u,String text,AtomicBoolean cancel)throws IOException{if(cancel.get())throw new IOException("已取消");try(OutputStream o=getContentResolver().openOutputStream(u,"w")){if(o==null)throw new IOException("文件无法写入");o.write(text.getBytes(StandardCharsets.UTF_8));o.flush();}}
 String fileTitle(Uri uri){try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()){String n=c.getString(0);if(n!=null){n=n.replaceFirst("(?i)\\.(md|markdown|txt)$","");return n.substring(0,Math.min(Note.MAX_TITLE,n.length()));}}}catch(Exception ignored){}return "导入笔记";}
 @Override public void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();
  if(request==BACKUP_EXPORT)runTask("正在导出备份",c->{write(u,NoteCodec.backup(store.backup()),c);return "已导出 JSON，未包含连接凭据。";});
  else if(request==BACKUP_IMPORT)runTask("正在导入备份",c->{List<Note> notes=NoteCodec.parseBackup(decode(read(u,NoteCodec.MAX_BACKUP_BYTES,c)));if(c.get())throw new IOException("已取消");int n=store.importNotes(notes);return "已导入 "+n+" 条笔记；现有不同内容未覆盖。";});
  else if(request==NOTE_EXPORT){String id=pendingExportId;pendingExportId="";runTask("正在导出 Markdown",c->{Note n=store.get(id);if(n==null||n.deleted)throw new IOException("文件对应笔记已不存在");write(u,"# "+Note.safeTitle(n.title)+"\n\n"+n.body,c);return "已导出 Markdown 原文。";});}
  else if(request==TEXT_IMPORT)runTask("正在导入文本",c->{String text=decode(read(u,NoteCodec.MAX_FILE_BYTES,c));if(text.length()>Note.MAX_BODY)throw new IOException("文件正文超过 80000 字符");if(c.get())throw new IOException("已取消");store.importNotes(Collections.singletonList(Note.fresh(fileTitle(u),text,"","")));return "已作为新笔记导入。";});
 }
 void openPublic(String link){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(link)));}catch(Exception e){brief("没有可用浏览器");}}
 String version(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){return "1.0.0";}}
 void about(){LinearLayout l=v();l.setPadding(dp(18),dp(12),dp(18),dp(12));LinearLayout line=row();ImageView avatar=new ImageView(this);avatar.setImageResource(R.drawable.author_avatar);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(shape(card,28));avatar.setClipToOutline(true);line.addView(avatar,dp(55),dp(55));TextView who=label("  entern1t1",20,ink,true);line.addView(who,new LinearLayout.LayoutParams(0,-2,1));l.addView(line);gap(l,12);l.addView(label("笺间 NoteSpace · "+version(),18,ink,true));gap(l,9);l.addView(label("轻量的离线笔记本，支持随手记录、标签整理、Markdown 和可选 WebDAV 同步。笔记默认保存在本机，连接密码加密保存。",14,muted,false));gap(l,10);l.addView(button("GitHub · entern1t1",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/entern1t1")));}catch(Exception e){brief("没有可用浏览器");}}),-1,dp(46));gap(l,9);l.addView(button("项目源码 · NoteSpace",()->openPublic("https://github.com/entern1t1/NoteSpace")),-1,dp(46));gap(l,8);l.addView(button("版本更新 · Releases",()->openPublic("https://github.com/entern1t1/NoteSpace/releases")),-1,dp(46));gap(l,8);l.addView(label("PolyForm Noncommercial 1.0.0 · 个人使用与非商业分享。完整许可证随源码提供。",13,muted,false));ScrollView s=new ScrollView(this);s.addView(l);dialog().setTitle("关于笺间").setView(s).setPositiveButton("确定",null).show();}
 @Override public void onBackPressed(){if(busy){brief("任务正在处理，请先取消");return;}if(screen.equals("editor"))leaveEditor();else if(screen.equals("settings"))showHome();else super.onBackPressed();}
}
