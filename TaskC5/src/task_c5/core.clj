(ns task-c5.core)

(def eat-attempts (atom 0))

(defn fork [id]
  {:id id,
   :used-counter (ref 0)})

(defn philosopher [id left-fork right-fork dining-time thinking-time]
  {:id id
   :left-fork left-fork
   :right-fork right-fork
   :dining-time dining-time
   :thinking-time thinking-time})

(defn eat [phil food]
  (dosync
    (when (pos? @food)
      (swap! eat-attempts inc)
      (Thread/sleep (:dining-time phil))
      (alter (:used-counter (:left-fork phil)) inc)
      (alter (:used-counter (:right-fork phil)) inc)
      (alter food dec))))

(defn dine [phil food]
  (future
    (while (pos? @food)
      (Thread/sleep (:thinking-time phil))
      (eat phil food))))

(defn cyclic-pairs [lst]
  (partition 2 1 (concat lst [(first lst)])))

(defn start-dinner [number init-food dining-time thinking-time]
  (reset! eat-attempts 0)
  (let [food (ref init-food)
        forks (mapv fork (range number))]
    (->> forks
         (cyclic-pairs)
         (map (fn [[left right]] 
                (philosopher (:id left) left right dining-time thinking-time)))
         (mapv #(dine % food))
         (doall)
         (run! deref))
    (map #(hash-map :id (:id %), :used @(:used-counter %)) forks)))
