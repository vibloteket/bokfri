FROM php:8.4-apache-bookworm AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends \
        libfreetype6-dev libjpeg62-turbo-dev libpng-dev libwebp-dev libonig-dev libsqlite3-dev libzip-dev \
    && docker-php-ext-configure gd --with-freetype --with-jpeg --with-webp \
    && docker-php-ext-install -j"$(nproc)" gd mbstring pdo_sqlite zip opcache \
    && a2enmod rewrite headers expires remoteip \
    && rm -rf /var/lib/apt/lists/*

FROM runtime AS application
ARG FLARUM_VERSION=2.1.0
ARG FLARUM_ARCHIVE_SHA256=78a0102a7c880234dcbc976e1568e4bc214126dce6162184346a2970776c74c6
ARG SWEDISH_VERSION=2.0.4
# SQLite-compatible 2.0.0 fork; pin the reviewed source, not a moving branch.
ARG SUBSCRIBED_COMMIT=cf7e7a3ec26423067e29dc1680a5e2b49e9b4cea
# Composer needs Git for the fork repository, only in this build stage.
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl git \
    && rm -rf /var/lib/apt/lists/*
COPY --from=composer:2.10.3 /usr/bin/composer /usr/local/bin/composer
WORKDIR /opt/flarum
# Official PHP 8.4 installation bundle, WITH public/, including its locked dependencies.
RUN curl --fail --show-error --location --retry 3 \
        "https://github.com/flarum/installation-packages/raw/main/packages/v2.x/v${FLARUM_VERSION}/flarum-v${FLARUM_VERSION}-php8.4.tar.gz" \
        --output /tmp/flarum.tar.gz \
    && echo "${FLARUM_ARCHIVE_SHA256}  /tmp/flarum.tar.gz" | sha256sum --check --strict - \
    && tar -xzf /tmp/flarum.tar.gz --no-same-owner -C /opt/flarum \
    && rm /tmp/flarum.tar.gz \
    && test -f public/index.php && test -f vendor/autoload.php && test -f composer.lock \
    && composer config github-protocols https \
    && composer config repositories.subscribed vcs https://github.com/vibloteket/subscribed \
    && composer require "flarum-lang/swedish:${SWEDISH_VERSION}" "fof/first-post-approval:2.1.1" "fof/subscribed:2.x-dev#${SUBSCRIBED_COMMIT} as 2.0.0" --no-update --no-interaction --no-scripts \
    && composer update flarum-lang/swedish fof/first-post-approval fof/subscribed --no-dev --no-interaction --no-scripts --prefer-dist --optimize-autoloader

FROM runtime
WORKDIR /opt/flarum
COPY --from=application /opt/flarum ./
COPY apache.conf /etc/apache2/sites-available/000-default.conf
COPY php.ini /usr/local/etc/php/conf.d/forum.ini
COPY entrypoint.sh /usr/local/bin/forum-entrypoint
COPY install-forum.php /opt/flarum/install-forum.php
COPY enable-first-post.php /opt/flarum/enable-first-post.php
RUN mkdir -p /opt/flarum-seed \
    && cp -a storage /opt/flarum-seed/storage \
    && cp -a public/assets /opt/flarum-seed/assets \
    && rm -rf storage public/assets \
    && ln -s /data/storage storage \
    && ln -s /data/assets public/assets \
    && ln -s /data/config.php config.php \
    && chown www-data:www-data /opt/flarum \
    && chmod +x /usr/local/bin/forum-entrypoint
VOLUME ["/data"]
EXPOSE 80
ENTRYPOINT ["forum-entrypoint"]
CMD ["apache2-foreground"]
