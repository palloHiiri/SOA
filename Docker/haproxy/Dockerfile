FROM haproxy:3.2-alpine

USER root
RUN apk add --no-cache curl

COPY haproxy.cfg /usr/local/etc/haproxy/haproxy.cfg
COPY entrypoint.sh /usr/local/bin/railbooking-haproxy-entrypoint
RUN chmod +x /usr/local/bin/railbooking-haproxy-entrypoint

ENTRYPOINT ["/usr/local/bin/railbooking-haproxy-entrypoint"]
