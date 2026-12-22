package dev.lens;

import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import org.postgresql.PGConnection;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class Importer implements ApplicationRunner {
    private final JdbcTemplate db;
    Importer(JdbcTemplate db) { this.db=db; }

    @Transactional(rollbackFor=Exception.class)
    public void run(ApplicationArguments args) throws Exception {
        db.execute("lock table imports in exclusive mode");
        for(int m=1;m<=3;m++) {
            String file="2024-0"+m+".csv.gz";
            if (db.queryForObject("select exists(select 1 from imports where source=?)",Boolean.class,file))
                continue;
            try(var stream=new GZIPInputStream(Files.newInputStream(Path.of("data",file)))) {
                long rows=db.execute((ConnectionCallback<Long>) conn -> {
                    try {
                        return conn.unwrap(PGConnection.class).getCopyAPI()
                            .copyIn("copy flights from stdin with (format csv,header true)",stream);
                    } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                });
                if(rows==0) throw new IllegalStateException("Empty month");
                db.update("insert into imports(source,rows_loaded) values (?,?)",file,rows);
            }
        }
        db.execute("analyze flights");
    }
}
