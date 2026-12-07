import java.net.URI;
import java.net.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

final class Engine {
    static final int LIMIT=2*1024*1024;
    static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    record Result(int status,long millis,String headers,String body,int bytes,boolean truncated){}
    static Result send(String method,String address,String headers,String body) throws Exception {
        URI uri=URI.create(address.strip());
        if (!Set.of("http","https").contains(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null) throw new IllegalArgumentException("Use an HTTP(S) URL without embedded credentials.");
        if (!Set.of("GET","POST","PUT","PATCH","DELETE","HEAD","OPTIONS").contains(method)) throw new IllegalArgumentException("Unsupported method");
        HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(25));
        for(String line:headers.split("\\R")) {
            if(line.isBlank()) continue;
            int i=line.indexOf(':'); if(i<1) throw new IllegalArgumentException("Expected Header: value");
            b.header(line.substring(0,i).strip(),line.substring(i+1).strip());
        }
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>LIMIT) throw new IllegalArgumentException("Request body exceeds 2 MiB");
        b.method(method, bytes.length==0?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofByteArray(bytes));
        long start=System.nanoTime();
        // A bounded subscriber cancels the subscription as soon as the preview limit is exceeded.
        var pending=CLIENT.sendAsync(b.build(),info->new Bounded());
        HttpResponse<byte[]> r;
        try{r=pending.get(30,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){pending.cancel(true);throw e;}
        byte[] data=r.body(); boolean cut=data.length>LIMIT;
        StringBuilder h=new StringBuilder();r.headers().map().forEach((k,v)->v.forEach(x->h.append(k).append(": ").append(x).append('\n')));
        return new Result(r.statusCode(),(System.nanoTime()-start)/1_000_000,h.toString(),new String(data,0,Math.min(data.length,LIMIT),StandardCharsets.UTF_8),Math.min(data.length,LIMIT),cut);
    }
    static final class Bounded implements HttpResponse.BodySubscriber<byte[]> {
        final java.util.concurrent.CompletableFuture<byte[]> future=new java.util.concurrent.CompletableFuture<>();
        final ByteArrayOutputStream out=new ByteArrayOutputStream();java.util.concurrent.Flow.Subscription sub;
        public java.util.concurrent.CompletionStage<byte[]> getBody(){return future;}
        public void onSubscribe(java.util.concurrent.Flow.Subscription s){sub=s;s.request(1);}
        public void onNext(List<java.nio.ByteBuffer> buffers){try{for(var buf:buffers){int n=Math.min(buf.remaining(),LIMIT+1-out.size());byte[] a=new byte[n];buf.get(a);out.write(a);if(out.size()>LIMIT){sub.cancel();future.complete(out.toByteArray());return;}}sub.request(1);}catch(Exception e){sub.cancel();future.completeExceptionally(e);}}
        public void onError(Throwable t){future.completeExceptionally(t);}
        public void onComplete(){future.complete(out.toByteArray());}
    }
}
