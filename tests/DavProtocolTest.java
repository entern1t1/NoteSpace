package com.xz1.notespace;
import com.sun.net.httpserver.*;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Loopback-only protocol fixture. JVM's test truststore is configured by test runner. */
public final class DavProtocolTest {
 static int checks;static void ck(boolean v,String m){if(!v)throw new AssertionError(m);checks++;}
 interface Checked{void run()throws Exception;}
 static void rejected(Checked c,String m)throws Exception{try{c.run();throw new AssertionError(m);}catch(AssertionError e){throw e;}catch(Exception expected){checks++;}}
 static void send(HttpExchange e,int status,byte[] b)throws IOException{e.sendResponseHeaders(status,b.length);try(OutputStream out=e.getResponseBody()){out.write(b);}finally{e.close();}}
 public static void main(String[] args)throws Exception{
  KeyStore ks=KeyStore.getInstance("PKCS12");try(InputStream in=Files.newInputStream(Paths.get(args[0]))){ks.load(in,"testonly123".toCharArray());}
  KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,"testonly123".toCharArray());SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(km.getKeyManagers(),null,null);
  HttpsServer server=HttpsServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setHttpsConfigurator(new HttpsConfigurator(ssl));Map<String,byte[]> files=new HashMap<>();List<String> requests=Collections.synchronizedList(new ArrayList<>());String auth="Basic "+Base64.getEncoder().encodeToString("fixture:fake-password".getBytes(StandardCharsets.UTF_8));
  server.createContext("/dav/NoteSpace/",e->{String method=e.getRequestMethod(),path=e.getRequestURI().getPath();requests.add(method+" "+path);if(!auth.equals(e.getRequestHeaders().getFirst("Authorization"))){send(e,401,new byte[0]);return;}
   if(method.equals("PROPFIND")){if(!"1".equals(e.getRequestHeaders().getFirst("Depth"))){send(e,400,new byte[0]);return;}send(e,207,"<d:multistatus xmlns:d=\"DAV:\"/>".getBytes(StandardCharsets.UTF_8));}
   else if(method.equals("MKCOL"))send(e,201,new byte[0]);
   else if(method.equals("PUT")){if(!"*".equals(e.getRequestHeaders().getFirst("If-None-Match"))){send(e,400,new byte[0]);return;}byte[] data=e.getRequestBody().readAllBytes();if(files.containsKey(path))send(e,412,new byte[0]);else{files.put(path,data);send(e,201,new byte[0]);}}
   else if(method.equals("GET")){if(path.contains("00000000-0000-0000-0000-000000000001")){e.getResponseHeaders().set("Location","https://127.0.0.1:"+server.getAddress().getPort()+"/redirect");send(e,302,new byte[0]);}else if(files.containsKey(path))send(e,200,files.get(path));else send(e,404,new byte[0]);}
   else send(e,405,new byte[0]);
  });server.createContext("/redirect",e->{requests.add("REDIRECT");send(e,200,new byte[0]);});server.start();
  try{
   URI root=DavAddress.collection("https://127.0.0.1:"+server.getAddress().getPort()+"/dav/NoteSpace/");DavClient client=new DavClient(new Secrets.Config(root,"fixture","fake-password"),new AtomicBoolean(false));
   byte[] xml="<test/>".getBytes(StandardCharsets.UTF_8);
   ck(client.request("PROPFIND",root,xml,"application/xml",null,1000).code==207,"actual HTTPS PROPFIND");ck(client.request("MKCOL",root,null,null,null,0).code==201,"actual HTTPS MKCOL");
   Note n=Note.fresh("test","body","","");Revision r=Revision.snapshot(n);URI child=URI.create(root.toString()+r.filename());byte[] content="synthetic revision bytes".getBytes(StandardCharsets.UTF_8);
   ck(client.request("PUT",child,content,"application/json","*",0).code==201,"HTTPS conditional create");
   ck(client.request("PUT",child,"do-not-overwrite".getBytes(StandardCharsets.UTF_8),"application/json","*",0).code==412,"conditional collision");
   DavClient.Response got=client.request("GET",child,null,null,null,1024);ck(got.code==200&&Arrays.equals(got.data,content),"GET preserved original bytes");
   rejected(()->client.request("GET",child,null,null,null,4),"response cap");
   int before=requests.size();rejected(()->client.request("PUT",child,content,"application/json",null,0),"unconditional PUT refused");rejected(()->client.request("DELETE",child,null,null,null,0),"DELETE refused");rejected(()->client.request("GET",URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/dav/NoteSpace/"+r.filename()),null,null,null,1024),"HTTP refused");rejected(()->client.request("GET",URI.create(root.toString().replace("NoteSpace","other")+r.filename()),null,null,null,1024),"folder escape refused");ck(requests.size()==before,"rejections occur before network");
   URI redirect=URI.create(root.toString()+"nt-00000000-0000-0000-0000-000000000001-"+Note.uuid()+".json");rejected(()->client.request("GET",redirect,null,null,null,1024),"redirect refused");ck(!requests.contains("REDIRECT"),"never follows redirect");
   AtomicBoolean canceled=new AtomicBoolean(true);DavClient stopped=new DavClient(new Secrets.Config(root,"fixture","fake-password"),canceled);rejected(()->stopped.request("PROPFIND",root,xml,"application/xml",null,1000),"canceled operation");
   System.out.println(checks+" localhost HTTPS transport, conditional write, redirect, bounds and cancellation checks passed.");
  }finally{server.stop(0);}
 }
}
