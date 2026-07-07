package io.fixloop.web;

import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.HitlResolver;
import io.javalin.Javalin;

import java.util.function.Function;

/**
 * Web 仪表盘（§五.9）：启动 run、观察状态、HITL 审批。
 * harness 内核不依赖 web；WebServer 仅作观察与 HITL 入口。
 */
public class WebServer {

    private static final String HTML = """
            <!DOCTYPE html><html><head><meta charset="utf-8"><title>FixLoop</title></head>
            <body>
            <h1>FixLoop Harness</h1>
            <button onclick="start()">启动 run</button>
            <pre id="state">未启动</pre>
            <button onclick="approve()">批准</button>
            <button onclick="deny()">拒绝</button>
            <script>
            let id=null;
            async function start(){id=await (await fetch('/api/run',{method:'POST'})).text();poll();}
            async function poll(){if(!id)return;const s=await (await fetch('/api/run/'+id)).text();document.getElementById('state').textContent=s;if(s.includes('"finished":false'))setTimeout(poll,300);}
            function approve(){if(id)fetch('/api/run/'+id+'/approve',{method:'POST'});}
            function deny(){if(id)fetch('/api/run/'+id+'/deny',{method:'POST'});}
            </script>
            </body></html>
            """;

    private final RunRegistry registry;
    private final int requestedPort;
    private final Function<HitlResolver, AgentLoop> factory;
    private Javalin app;
    private int actualPort;

    public WebServer(RunRegistry registry, int requestedPort, Function<HitlResolver, AgentLoop> factory) {
        this.registry = registry;
        this.requestedPort = requestedPort;
        this.factory = factory;
    }

    public void start() {
        app = Javalin.create();
        app.get("/", ctx -> ctx.html(HTML));
        app.post("/api/run", ctx -> ctx.result(registry.startRun(factory)));
        app.get("/api/run/{id}", ctx -> {
            ctx.contentType("application/json");
            ctx.result(registry.stateJson(ctx.pathParam("id")));
        });
        app.post("/api/run/{id}/approve", ctx -> {
            registry.approve(ctx.pathParam("id"));
            ctx.result("approved");
        });
        app.post("/api/run/{id}/deny", ctx -> {
            registry.deny(ctx.pathParam("id"));
            ctx.result("denied");
        });
        app.start(requestedPort);
        actualPort = app.port();
    }

    public int port() {
        return actualPort;
    }

    public void stop() {
        if (app != null) {
            app.stop();
        }
    }
}
