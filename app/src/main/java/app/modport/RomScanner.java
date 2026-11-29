package app.modport;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Read-only filename/metadata scan. Never opens, extracts, moves, or writes ROM contents. */
final class RomScanner {
    private static final String DIR = DocumentsContract.Document.MIME_TYPE_DIR;
    private static final int MAX_DOCUMENTS = 50000, MAX_ROMS = 15000, MAX_DEPTH = 32;
    private final ContentResolver resolver;
    interface Progress { void update(String message); }
    private static final class Folder {
        String id, path; int depth;
        Folder(String id,String path,int depth) {this.id=id;this.path=path;this.depth=depth;}
    }
    RomScanner(ContentResolver resolver) { this.resolver=resolver; }
    static String identity(String raw) {
        Uri uri=Uri.parse(raw);
        return uri.getAuthority()+"#"+DocumentsContract.getDocumentId(uri);
    }

    static String systemFor(String name) {
        int dot=name.lastIndexOf('.');
        if(dot<0) return null;
        switch(name.substring(dot+1).toLowerCase(Locale.ROOT)) {
            case "nes": case "fds": return "NES";
            case "sfc": case "smc": return "SNES";
            case "gb": return "Game Boy";
            case "gbc": return "Game Boy Color";
            case "gba": return "Game Boy Advance";
            case "nds": return "Nintendo DS";
            case "3ds": case "cci": return "Nintendo 3DS";
            case "n64": case "z64": case "v64": return "Nintendo 64";
            case "gcm": case "rvz": return "GameCube / Wii";
            case "wbfs": return "Wii";
            case "md": case "gen": case "smd": return "Mega Drive / Genesis";
            case "sms": return "Master System";
            case "gg": return "Game Gear";
            case "pce": return "PC Engine";
            case "a26": return "Atari 2600";
            case "a78": return "Atari 7800";
            case "ngp": case "ngc": return "Neo Geo Pocket";
            case "ws": case "wsc": return "WonderSwan";
            case "iso": case "bin": case "cue": case "chd": case "pbp": case "cso":
                return "Disc image / descriptor (system unconfirmed)";
            case "m3u": return "Disc playlist (not a ROM image)";
            case "zip": case "7z": return "Archive (contents not inspected)";
            default: return null;
        }
    }

    JSONObject scan(Uri tree, Progress progress) throws Exception {
        String rootId=DocumentsContract.getTreeDocumentId(tree);
        Uri rootDoc=DocumentsContract.buildDocumentUriUsingTree(tree,rootId);
        String label;
        try(Cursor c=resolver.query(rootDoc,new String[]{
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE},null,null)) {
            if(c==null||!c.moveToFirst()||!DIR.equals(c.getString(1)))
                throw new IOException("The selected ROM folder is unavailable. Choose the folder again to restore read access.");
            label=c.getString(0);
        }
        JSONArray roms=new JSONArray();
        Map<String,String> companionArt=new HashMap<>();
        Set<String> seenFolders=new HashSet<>(),seenFiles=new HashSet<>();
        ArrayDeque<Folder> queue=new ArrayDeque<>();queue.add(new Folder(rootId,"",0));
        int documents=0,folders=0,warnings=0,archives=0;
        boolean limited=false;
        long started=System.nanoTime();
        outer: while(!queue.isEmpty()) {
            if(System.nanoTime()-started>90L*1000000000L) {limited=true;break;}
            Folder folder=queue.removeFirst();
            if(!seenFolders.add(folder.id)) continue;
            progress.update("Scanning "+(folder.path.isEmpty()?label:folder.path)+"\n"+roms.length()+" matching files found");
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,folder.id);
            try(Cursor c=resolver.query(children,new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE},null,null)) {
                if(c==null) throw new IOException("Folder provider returned no results.");
                folders++;
                while(c.moveToNext()) {
                    if(++documents>MAX_DOCUMENTS||roms.length()>=MAX_ROMS||
                            System.nanoTime()-started>90L*1000000000L) {limited=true;break outer;}
                    String id=c.getString(0),name=c.getString(1),mime=c.getString(2);
                    if(id==null||name==null) {warnings++;continue;}
                    String path=folder.path.isEmpty()?name:folder.path+"/"+name;
                    if(DIR.equals(mime)) {
                        if(folder.depth>=MAX_DEPTH) {warnings++;continue;}
                        queue.addLast(new Folder(id,path,folder.depth+1));
                        continue;
                    }
                    String system=systemFor(name);
                    if(name.matches("(?i).*\\.(png|jpg|jpeg|webp)$"))
                        companionArt.put(path.replaceFirst("(?i)\\.[^.]+$","").toLowerCase(Locale.ROOT),
                                DocumentsContract.buildDocumentUriUsingTree(tree,id).toString());
                    if(system==null||!seenFiles.add(id)) continue;
                    boolean archive=system.startsWith("Archive");
                    if(archive)archives++;
                    JSONObject rom=new JSONObject().put("name",name).put("path",path)
                            .put("system",system).put("archive",archive)
                            .put("size",c.isNull(3)?-1:c.getLong(3))
                            .put("uri",DocumentsContract.buildDocumentUriUsingTree(tree,id).toString());
                    roms.put(rom);
                }
            } catch(Exception error) {
                if(folder.depth==0) throw new IOException("Could not read the ROM folder. Nothing in your previous scan was replaced. "+error.getMessage(),error);
                warnings++;
            }
        }
        for(int i=0;i<roms.length();i++){
            JSONObject rom=roms.getJSONObject(i);
            String art=companionArt.get(rom.getString("path").replaceFirst("(?i)\\.[^.]+$","").toLowerCase(Locale.ROOT));
            if(art!=null)rom.put("artworkUri",art);
        }
        return new JSONObject().put("uri",tree.toString()).put("label",label==null?"ROM folder":label)
                .put("roms",roms).put("scannedAt",System.currentTimeMillis()).put("folders",folders)
                .put("warnings",warnings).put("limited",limited).put("archives",archives);
    }
}
