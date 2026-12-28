# Tools of the RNF tests: the election generator and the verifier. Context: root of the repository
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
	mvn -B -pl openurna-core,verifier -am install -DskipTests \
	&& mvn -B -f rnf-tests/pom.xml package \
	&& cp rnf-tests/target/rnf-tests-*.jar /rnf.jar \
	&& cp verifier/target/verifier-*.jar /verifier.jar

FROM eclipse-temurin:25-jre
COPY --from=build /rnf.jar /verifier.jar /app/
WORKDIR /work
