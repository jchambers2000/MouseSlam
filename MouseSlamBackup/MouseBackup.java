import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.nio.channels.*;
import java.security.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.file.StandardOpenOption.*;
class MouseBackup {
 static final long GB=1L<<30;
 static final int KEEP=3;
 static final long RESERVE=25*GB;
 static final String PREFIX="MouseSlam-v1-";
 static Path root, dest;
 static long free() throws IOException {return Files.getFileStore(dest).getUsableSpace();}
 static void check(boolean b,String msg)throws IOException{if(!b)throw new IOException(msg);}
 static String key(Path p){return root.relativize(p).toString().replace('\\','/');}
 static boolean exclude(String s){
  String k=s.toLowerCase(Locale.ROOT);
  return Set.of("logs","cache","libraries","versions","crash-reports","bluemap/web","bluemap/maps","plugins/bluemap/web","plugins/bluemap/maps","backups").contains(k)||k.endsWith("/session.lock");
 }
 static List<Path> list()throws IOException{
  List<Path> files=new ArrayList<>();
  Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
   public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a)throws IOException{
    if(exclude(key(p)))return FileVisitResult.SKIP_SUBTREE;
    check(!a.isSymbolicLink()&&!a.isOther(),"Unsupported junction "+p);
    return FileVisitResult.CONTINUE;
   }
   public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{
    if(!exclude(key(p))){check(a.isRegularFile(),"Unsupported link or special file "+p);files.add(p);}
    return FileVisitResult.CONTINUE;
   }
  });
  return files;
 }
 static String copy(InputStream in,OutputStream out)throws Exception{
  var md=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[131072];int n;long count=0;
  while((n=in.read(buf))!=-1){out.write(buf,0,n);md.update(buf,0,n);count+=n;
   if(count>=16*1024*1024){check(free()>RESERVE+64*1024*1024,"Low space");count=0;}
  }
  return HexFormat.of().formatHex(md.digest());
 }
 static void run(String mode)throws Exception{
  for(String s:List.of("world/level.dat","server.properties","start.bat"))check(Files.isRegularFile(root.resolve(s)),"Missing "+s);
  var files=list();long bytes=0;for(Path p:files)bytes+=Files.size(p);
  System.out.printf(Locale.ROOT,"%d files, %.2f GiB input, %.2f GiB free, 25 GiB reserve%n",files.size(),bytes/(double)GB,free()/(double)GB);
  if(mode.equals("estimate"))return;
  check(free()>RESERVE+bytes+GB,"Insufficient room for another backup plus reserve and 1 GiB margin");
  var hashes=new HashMap<String,String>();
  String id=PREFIX+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+"-"+mode;
  Path tmp=dest.resolve(id+".partial"), out=dest.resolve(id+".zip");
  try{
   try(var z=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp,CREATE_NEW,WRITE)))){
    z.setLevel(1);int i=0;
    for(Path p:files){
     if(i++%64==0)check(free()>RESERVE+64*1024*1024,"Low space during backup");
     var e=new ZipEntry(key(p));e.setTime(Files.getLastModifiedTime(p).toMillis());z.putNextEntry(e);
     try(var in=Files.newInputStream(p)){hashes.put(key(p),copy(in,z));}z.closeEntry();
    }
   }
   try(var z=new ZipFile(tmp.toFile())){
    check(z.size()==hashes.size(),"File count mismatch");
    for(var e:hashes.entrySet())try(var in=z.getInputStream(z.getEntry(e.getKey()))){
     check(copy(in,OutputStream.nullOutputStream()).equals(e.getValue()),"Verify failed "+e.getKey());
    }
   }
   check(free()>RESERVE,"Reserve reached");Files.move(tmp,out);
   System.out.println("Verified every entry against source SHA-256: "+out);
  }finally{Files.deleteIfExists(tmp);}
  try(var paths=Files.list(dest)){
   var old=paths.filter(p->p.getFileName().toString().matches("MouseSlam-v1-[0-9]{8}-[0-9]{6}-[0-9]{3}-(offline|snapshot)\\.zip"))
   .sorted(Comparator.reverseOrder()).skip(KEEP).toList();
   for(Path p:old){Files.delete(p);System.out.println("Rotated "+p);}
  }
 }
 public static void main(String[] args)throws Exception{
  String mode=args[0];root=Path.of(args[1]).toAbsolutePath().normalize();dest=Path.of(args[2]).toAbsolutePath().normalize();
  check(!dest.startsWith(root),"Destination within source");Files.createDirectories(dest);
  check(Set.of("estimate","snapshot","offline").contains(mode),"Unknown mode");
  try(var gate=FileChannel.open(dest.resolve(".backup.lock"),CREATE,WRITE);var lock=gate.tryLock()){
   check(lock!=null,"Backup already running");
   if(mode.equals("offline")){
    try(var w=FileChannel.open(root.resolve("world/session.lock"),WRITE);var l=w.tryLock()){
     check(l!=null,"Stop Paper first");run(mode);
    }
   }else run(mode);
  }
 }
}
