# 빌드 산출물을 비특권 사용자로 실행하는 최소 Java 21 런타임 이미지입니다.
FROM azul/zulu-openjdk:21

# PDF 렌더링에 사용하는 나눔고딕을 기존 폰트 경로에 배치한다.
COPY src/main/resources/fonts/NanumGothic.ttf /usr/share/fonts/truetype/nanum/NanumGothic.ttf

RUN groupadd --system pingdom \
    && useradd --system --gid pingdom --home-dir /app --shell /usr/sbin/nologin pingdom \
    && mkdir -p /app \
    && chown pingdom:pingdom /app

WORKDIR /app
COPY --chown=pingdom:pingdom build/libs/*.jar app.jar

USER pingdom:pingdom

ENTRYPOINT ["java", "-jar", "app.jar"]
