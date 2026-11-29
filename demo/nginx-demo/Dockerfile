FROM nginx:1.30.8-alpine

ARG SERVICE_CONF=nw-storefront.conf
ARG HTML_DIR=html/nw-storefront

COPY demo/nginx-demo/nginx.conf /etc/nginx/nginx.conf
COPY demo/nginx-demo/${SERVICE_CONF} /etc/nginx/conf.d/default.conf
COPY demo/nginx-demo/${HTML_DIR} /usr/share/nginx/html

RUN chown -R nginx:nginx /var/cache/nginx /var/log/nginx /etc/nginx/conf.d /usr/share/nginx/html

USER nginx
EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
