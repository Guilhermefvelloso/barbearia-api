# Imagem de produção, feita para o Container Runtime da Vercel. No computador, a API continua com ./mvnw spring-boot:run.

FROM eclipse-temurin:21-jdk AS compilacao
WORKDIR /projeto
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Sem o código, só baixa as dependências. Enquanto o pom.xml não mudar, o Docker reaproveita esta etapa.
RUN sh mvnw -B -ntp -q package -Dmaven.test.skip=true -Dspring-boot.repackage.skip=true
COPY src/main src/main
RUN sh mvnw -B -ntp -q package -Dmaven.test.skip=true \
    && java -Djarmode=tools -jar target/barbearia-api-*.jar extract --destination /api \
    && mv /api/barbearia-api-*.jar /api/api.jar

FROM eclipse-temurin:21-jre
WORKDIR /api
COPY --from=compilacao /api ./
ENV SPRING_PROFILES_ACTIVE=producao
# Liga a API uma vez, sem banco, e guarda as classes já lidas (AppCDS). Com isso, cada instância começa mais rápido.
# O Java só aceita essas classes se a data dos .jar for a mesma. Como a Vercel muda as datas, elas são zeradas antes.
RUN touch -d @0 api.jar lib/*.jar \
    && java -XX:ArchiveClassesAtExit=api.jsa -XX:+UseSerialGC -Dspring.context.exit=onRefresh -jar api.jar \
    --PGHOST=localhost --PGDATABASE=nenhum --PGUSER=ninguem --PGPASSWORD=nenhuma \
    --spring.flyway.enabled=false --spring.jpa.hibernate.ddl-auto=none \
    --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    --spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
# Um usuário sem nome nem privilégios. Os arquivos acima são do root, então ele só consegue ler.
USER 10001:10001
# O java é o processo principal, para receber o aviso de desligamento e terminar os pedidos em andamento.
# TieredStopAtLevel=1 dispensa as otimizações demoradas, que disputariam o único processador com o início da API.
# aliveBypassWindowMs=-1 confere a conexão do banco antes de cada uso, porque ela pode cair com a instância em pausa.
ENTRYPOINT ["java", "-XX:SharedArchiveFile=api.jsa", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", \
    "-XX:MaxRAMPercentage=60", "-XX:+ExitOnOutOfMemoryError", "-Dcom.zaxxer.hikari.aliveBypassWindowMs=-1", \
    "-jar", "api.jar"]
